package com.capyjara.authorizationserver.oauth2;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputFilter;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.stereotype.Service;

/** Redis-backed authorization storage. Values use a versioned, filtered Java serialization format. */
@Service
public class RedisOAuth2AuthorizationService implements OAuth2AuthorizationService {

    private static final String KEY_PREFIX = "as:oauth2:authorization:";
    private static final String TOKEN_INDEX_PREFIX = "as:oauth2:token-index:";
    private static final String CODE_CONSUMED_PREFIX = "as:oauth2:code-consumed:";
    private static final String SERIALIZATION_HEADER = "capyjara-oauth2-authorization:v1:";
    private static final Duration INDEX_FALLBACK_TTL = Duration.ofMinutes(10);

    private static final DefaultRedisScript<Long> SAVE_SCRIPT = new DefaultRedisScript<>("""
            if ARGV[1] == '1' then
                local consumed = redis.call('SET', KEYS[2], '1', 'NX', 'EX', ARGV[2])
                if not consumed then return 0 end
            end
            redis.call('SET', KEYS[1], ARGV[3], 'EX', ARGV[4])
            for i = 3, #KEYS do
                redis.call('SET', KEYS[i], ARGV[5], 'EX', ARGV[4])
            end
            return 1
            """, Long.class);

    private final StringRedisTemplate redisTemplate;

    public RedisOAuth2AuthorizationService(StringRedisTemplate redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    @Override
    public void save(OAuth2Authorization authorization) {
        Objects.requireNonNull(authorization, "authorization cannot be null");

        String authorizationKey = authorizationKey(authorization.getId());
        OAuth2Authorization previous = readAuthorization(authorizationKey);
        if (isDuplicateAuthorizationCodeRedemption(previous, authorization)) {
            throw new IllegalStateException("Authorization code was already consumed");
        }
        boolean consumeAuthorizationCode = isAuthorizationCodeConsumed(previous, authorization);
        Duration ttl = authorizationTtl(authorization);
        long ttlSeconds = Math.max(1, ttl.toSeconds());

        List<String> keys = new ArrayList<>();
        keys.add(authorizationKey);
        keys.add(codeConsumedKey(authorization));
        List<String> tokenKeys = tokenIndexKeys(authorization);
        keys.addAll(tokenKeys);

        String payload = SERIALIZATION_HEADER + Base64.getEncoder().encodeToString(serialize(authorization));
        Long saved = redisTemplate.execute(SAVE_SCRIPT, keys,
                consumeAuthorizationCode ? "1" : "0",
                Long.toString(authorizationCodeTtlSeconds(authorization)),
                payload,
                Long.toString(ttlSeconds),
                authorization.getId());
        if (saved == null || saved != 1L) {
            throw new IllegalStateException("Authorization code was already consumed");
        }
    }

    @Override
    public void remove(OAuth2Authorization authorization) {
        if (authorization == null) {
            return;
        }
        List<String> keys = new ArrayList<>();
        keys.add(authorizationKey(authorization.getId()));
        keys.addAll(tokenIndexKeys(authorization));
        redisTemplate.delete(keys);
    }

    @Override
    public OAuth2Authorization findById(String id) {
        if (id == null) {
            return null;
        }
        return readAuthorization(authorizationKey(id));
    }

    @Override
    public OAuth2Authorization findByToken(String token, OAuth2TokenType tokenType) {
        if (token == null) {
            return null;
        }

        if (tokenType != null) {
            return findByTokenIndex(tokenType.getValue(), token);
        }
        for (String type : List.of(OAuth2ParameterNames.CODE, OAuth2TokenType.ACCESS_TOKEN.getValue(),
                OAuth2TokenType.REFRESH_TOKEN.getValue(), OidcParameterNames.ID_TOKEN)) {
            OAuth2Authorization authorization = findByTokenIndex(type, token);
            if (authorization != null) {
                return authorization;
            }
        }
        return null;
    }

    private OAuth2Authorization findByTokenIndex(String tokenType, String token) {
        String id = redisTemplate.opsForValue().get(tokenIndexKey(tokenType, token));
        return id == null ? null : findById(id);
    }

    private OAuth2Authorization readAuthorization(String key) {
        String payload = redisTemplate.opsForValue().get(key);
        if (payload == null) {
            return null;
        }
        if (!payload.startsWith(SERIALIZATION_HEADER)) {
            throw new IllegalStateException("Unsupported OAuth2 authorization serialization format");
        }
        byte[] bytes;
        try {
            bytes = Base64.getDecoder().decode(payload.substring(SERIALIZATION_HEADER.length()));
            try (ObjectInputStream input = new ObjectInputStream(new ByteArrayInputStream(bytes))) {
                input.setObjectInputFilter(RedisOAuth2AuthorizationService::serializationFilter);
                Object value = input.readObject();
                if (value instanceof OAuth2Authorization authorization) {
                    return authorization;
                }
            }
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to deserialize OAuth2 authorization", exception);
        }
        throw new IllegalStateException("Redis entry is not an OAuth2 authorization");
    }

    private static ObjectInputFilter.Status serializationFilter(ObjectInputFilter.FilterInfo info) {
        if (info.depth() > 64 || info.references() > 100_000 || info.streamBytes() > 10_000_000) {
            return ObjectInputFilter.Status.REJECTED;
        }
        Class<?> type = info.serialClass();
        if (type == null) {
            return ObjectInputFilter.Status.UNDECIDED;
        }
        while (type.isArray()) {
            type = type.getComponentType();
        }
        if (type.isPrimitive()) {
            return ObjectInputFilter.Status.ALLOWED;
        }
        String name = type.getName();
        if (name.startsWith("java.lang.") || name.startsWith("java.util.") || name.startsWith("java.time.")
                || name.startsWith("org.springframework.security.") || name.startsWith("org.springframework.util.")
                || name.startsWith("org.springframework.core.") || name.startsWith("com.nimbusds.")
                || name.startsWith("com.capyjara.")) {
            return ObjectInputFilter.Status.ALLOWED;
        }
        return ObjectInputFilter.Status.REJECTED;
    }

    private static byte[] serialize(OAuth2Authorization authorization) {
        try (ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                ObjectOutputStream output = new ObjectOutputStream(bytes)) {
            output.writeObject(authorization);
            output.flush();
            return bytes.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("Unable to serialize OAuth2 authorization", exception);
        }
    }

    private static List<String> tokenIndexKeys(OAuth2Authorization authorization) {
        List<String> keys = new ArrayList<>();
        addTokenIndex(keys, OAuth2ParameterNames.CODE, authorization.getToken(OAuth2AuthorizationCode.class));
        addTokenIndex(keys, OAuth2TokenType.ACCESS_TOKEN.getValue(), authorization.getAccessToken());
        addTokenIndex(keys, OAuth2TokenType.REFRESH_TOKEN.getValue(), authorization.getRefreshToken());
        addTokenIndex(keys, OidcParameterNames.ID_TOKEN, authorization.getToken(OidcIdToken.class));
        return keys;
    }

    private static void addTokenIndex(List<String> keys, String type, OAuth2Authorization.Token<?> token) {
        if (token != null && token.getToken() != null) {
            keys.add(tokenIndexKey(type, token.getToken().getTokenValue()));
        }
    }

    private static Duration authorizationTtl(OAuth2Authorization authorization) {
        Instant now = Instant.now();
        Instant expiry = null;
        OAuth2Authorization.Token<?>[] tokens = {
                authorization.getToken(OAuth2AuthorizationCode.class), authorization.getAccessToken(),
                authorization.getRefreshToken(), authorization.getToken(OidcIdToken.class)
        };
        for (OAuth2Authorization.Token<?> token : tokens) {
            if (token != null && token.getToken().getExpiresAt() != null
                    && (expiry == null || token.getToken().getExpiresAt().isAfter(expiry))) {
                expiry = token.getToken().getExpiresAt();
            }
        }
        if (expiry == null) {
            return INDEX_FALLBACK_TTL;
        }
        Duration ttl = Duration.between(now, expiry);
        return ttl.isNegative() || ttl.isZero() ? Duration.ofSeconds(1) : ttl;
    }

    private static boolean isAuthorizationCodeConsumed(
            OAuth2Authorization previous, OAuth2Authorization current) {
        if (previous == null) {
            return false;
        }
        OAuth2Authorization.Token<OAuth2AuthorizationCode> oldCode = previous.getToken(OAuth2AuthorizationCode.class);
        OAuth2Authorization.Token<OAuth2AuthorizationCode> newCode = current.getToken(OAuth2AuthorizationCode.class);
        return oldCode != null && !oldCode.isInvalidated() && newCode != null && newCode.isInvalidated();
    }

    private static boolean isDuplicateAuthorizationCodeRedemption(
            OAuth2Authorization previous, OAuth2Authorization current) {
        if (previous == null) {
            return false;
        }
        OAuth2Authorization.Token<OAuth2AuthorizationCode> oldCode = previous.getToken(OAuth2AuthorizationCode.class);
        OAuth2Authorization.Token<OAuth2AuthorizationCode> newCode = current.getToken(OAuth2AuthorizationCode.class);
        if (oldCode == null || !oldCode.isInvalidated() || newCode == null || !newCode.isInvalidated()) {
            return false;
        }

        String previousRefreshToken = tokenValue(previous.getRefreshToken());
        String currentRefreshToken = tokenValue(current.getRefreshToken());
        return !Objects.equals(previousRefreshToken, currentRefreshToken);
    }

    private static String tokenValue(OAuth2Authorization.Token<? extends OAuth2Token> token) {
        return token == null ? null : token.getToken().getTokenValue();
    }

    private static long authorizationCodeTtlSeconds(OAuth2Authorization authorization) {
        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        if (code == null || code.getToken().getExpiresAt() == null) {
            return INDEX_FALLBACK_TTL.toSeconds();
        }
        return Math.max(1, Duration.between(Instant.now(), code.getToken().getExpiresAt()).toSeconds());
    }

    private static String authorizationKey(String id) {
        return KEY_PREFIX + id;
    }

    private static String codeConsumedKey(OAuth2Authorization authorization) {
        OAuth2Authorization.Token<OAuth2AuthorizationCode> code = authorization.getToken(OAuth2AuthorizationCode.class);
        return CODE_CONSUMED_PREFIX + (code == null ? authorization.getId() : hash(OAuth2ParameterNames.CODE,
                code.getToken().getTokenValue()));
    }

    private static String tokenIndexKey(String type, String token) {
        return TOKEN_INDEX_PREFIX + hash(type, token);
    }

    private static String hash(String type, String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest((type + ":" + token).getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
