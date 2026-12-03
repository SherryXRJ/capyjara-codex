package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.security.Principal;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;

class RedisOAuth2AuthorizationServiceTest {

    @Test
    void savesAndRestoresAuthorizationAndIndexesCodeWithoutExposingItInRedisKeys() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get(anyString())).thenReturn(null);

        AtomicReference<String> storedValue = new AtomicReference<>();
        AtomicReference<List<String>> storedKeys = new AtomicReference<>();
        when(redisTemplate.execute(any(RedisScript.class), anyList(), any(Object[].class)))
                .thenAnswer(invocation -> {
                    storedKeys.set(invocation.getArgument(1));
                    storedValue.set(invocation.getArgument(4));
                    return 1L;
                });

        OAuth2Authorization authorization = authorization();
        String code = authorization.getToken(OAuth2AuthorizationCode.class).getToken().getTokenValue();

        RedisOAuth2AuthorizationService service = new RedisOAuth2AuthorizationService(redisTemplate);
        service.save(authorization);

        assertThat(storedKeys.get()).contains("as:oauth2:authorization:" + authorization.getId());
        assertThat(storedKeys.get()).noneMatch(key -> key.contains(code));
        assertThat(storedValue.get()).startsWith("capyjara-oauth2-authorization:v1:");

        when(values.get("as:oauth2:authorization:" + authorization.getId())).thenReturn(storedValue.get());
        OAuth2Authorization restored = service.findById(authorization.getId());

        assertThat(restored).isNotNull();
        assertThat(restored.getId()).isEqualTo(authorization.getId());
        assertThat(restored.getToken(OAuth2AuthorizationCode.class).getToken().getTokenValue()).isEqualTo(code);
        UsernamePasswordAuthenticationToken restoredPrincipal =
                restored.getAttribute(Principal.class.getName());
        assertThat(restoredPrincipal.getPrincipal()).isInstanceOf(AuthorizationServerUserPrincipal.class);
    }

    @Test
    void rejectsUnsupportedSerializationVersion() {
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        @SuppressWarnings("unchecked")
        ValueOperations<String, String> values = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(values);
        when(values.get("as:oauth2:authorization:unknown")).thenReturn("future-format:data");

        RedisOAuth2AuthorizationService service = new RedisOAuth2AuthorizationService(redisTemplate);

        assertThatThrownBy(() -> service.findById("unknown"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Unsupported OAuth2 authorization serialization format");
    }

    private static OAuth2Authorization authorization() {
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("redis-test-client")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://127.0.0.1/callback")
                .scope("openid")
                .build();
        AuthorizationServerUserPrincipal user = new TestAuthorizationPrincipal();
        UsernamePasswordAuthenticationToken principal = UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of(new SimpleGrantedAuthority("ROLE_USER")));
        OAuth2AuthorizationCode code = new OAuth2AuthorizationCode(
                UUID.randomUUID().toString(), Instant.now(), Instant.now().plusSeconds(60));

        return OAuth2Authorization.withRegisteredClient(client)
                .id(UUID.randomUUID().toString())
                .principalName("test-user")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(Set.of("openid"))
                .attribute(Principal.class.getName(), principal)
                .token(code)
                .build();
    }

    private static final class TestAuthorizationPrincipal implements AuthorizationServerUserPrincipal {

        @Override
        public int userId() {
            return 73;
        }

        @Override
        public UserTypeEnum userType() {
            return UserTypeEnum.WEB;
        }

        @Override
        public String displayName() {
            return "Redis Test User";
        }

        @Override
        public String email() {
            return "redis-test@example.com";
        }
    }
}
