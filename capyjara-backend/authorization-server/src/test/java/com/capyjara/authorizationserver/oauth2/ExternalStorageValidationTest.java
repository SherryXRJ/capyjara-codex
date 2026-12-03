package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.Principal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import com.capyjara.authorizationserver.authentication.CaptchaChallengeService;
import com.capyjara.authorizationserver.authentication.RedisLoginAttemptService;
import com.capyjara.authorizationserver.authentication.WebUserDetailsService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsent;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.http.MediaType;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties =
        "spring.session.data.redis.namespace=capyjara:authorization-server:external-validation")
@AutoConfigureMockMvc
@EnabledIfSystemProperty(named = "runExternalStorageValidation", matches = "true")
class ExternalStorageValidationTest {

    @Autowired
    private com.capyjara.authorizationserver.service.dictionary.DictionaryQueryService dictionaryQueries;

    @Autowired
    private com.capyjara.authorizationserver.service.dictionary.DictionaryManagementService dictionaries;

    @Autowired
    private org.springframework.transaction.PlatformTransactionManager transactionManager;

    @Autowired
    private com.alicp.jetcache.CacheManager dictionaryCacheManager;

    @Autowired
    private com.alicp.jetcache.anno.support.ConfigProvider cacheConfigProvider;

    @Autowired
    private com.alicp.jetcache.anno.support.ConfigMap cacheConfigMap;

    private static final Duration TEST_TTL = Duration.ofMinutes(1);

    @Autowired
    private RedisOAuth2AuthorizationService authorizationService;

    @Autowired
    private CaptchaChallengeService captchaChallengeService;

    @Autowired
    private RedisLoginAttemptService loginAttemptService;

    @Autowired
    private StringRedisTemplate redisTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RegisteredClientRepository registeredClientRepository;

    @Autowired
    private OAuth2AuthorizationConsentService consentService;

    @Autowired
    private WebUserDetailsService webUserDetailsService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    @SuppressWarnings("rawtypes")
    private SessionRepository sessionRepository;

    @Test
    void persistsAndRemovesRegisteredClientAndConsentInMySql() {
        String databaseId = UUID.randomUUID().toString();
        String clientId = "codex-check-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
        String principalName = "codex-validation-principal";
        assertTableExists("oauth2_registered_client");
        assertTableExists("oauth2_authorization_consent");

        RegisteredClient client = RegisteredClient.withId(databaseId)
                .clientId(clientId)
                .clientName("External validation client")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://127.0.0.1:18080/callback")
                .scope("openid")
                .clientSettings(ClientSettings.builder()
                        .requireProofKey(true)
                        .requireAuthorizationConsent(false)
                        .build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(3))
                        .refreshTokenTimeToLive(Duration.ofMinutes(10))
                        .build())
                .build();
        OAuth2AuthorizationConsent consent = OAuth2AuthorizationConsent.withId(databaseId, principalName)
                .authority(new SimpleGrantedAuthority("SCOPE_openid"))
                .build();

        try {
            registeredClientRepository.save(client);
            consentService.save(consent);

            RegisteredClient restoredClient = registeredClientRepository.findByClientId(clientId);
            assertThat(restoredClient).isNotNull();
            assertThat(restoredClient.getId()).isEqualTo(databaseId);
            assertThat(restoredClient.getTokenSettings().getAccessTokenTimeToLive())
                    .isEqualTo(Duration.ofMinutes(3));
            assertThat(consentService.findById(databaseId, principalName).getAuthorities())
                    .extracting(authority -> authority.getAuthority())
                    .containsExactly("SCOPE_openid");
        } finally {
            consentService.remove(consent);
            jdbcTemplate.update("DELETE FROM oauth2_registered_client WHERE id = ?", databaseId);
        }

        assertThat(registeredClientRepository.findByClientId(clientId)).isNull();
        assertThat(consentService.findById(databaseId, principalName)).isNull();
    }

    @Test
    void loadsTemporaryWebUserThroughMyBatisPlus() {
        String account = "cv" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        assertTableExists("sys_web_user");

        jdbcTemplate.update("""
                INSERT INTO sys_web_user
                    (account, display_name, user_status, password_hash, create_by, update_by, delete_flag)
                VALUES (?, ?, 'ENABLED', ?, 0, 0, 'NO')
                """, account, "Codex External Validation", passwordEncoder.encode("temporary-only-password"));

        try {
            var user = webUserDetailsService.loadUserByUsername(account.toUpperCase(java.util.Locale.ROOT));

            assertThat(user.getUsername()).isEqualTo(account);
            assertThat(user.getPassword()).startsWith("$2");
            assertThat(user.isEnabled()).isTrue();
        } finally {
            jdbcTemplate.update("DELETE FROM sys_web_user WHERE account = ?", account);
        }

        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM sys_web_user WHERE account = ?", Integer.class, account))
                .isZero();
    }

    @Test
    void authenticatesTemporaryMySqlUserAndPersistsSecurityContextInRedisSession() throws Exception {
        String account = "cv" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        String password = "Temporary-validation-password-42";
        String captchaId = UUID.randomUUID().toString();
        String captchaKey = "as:login:captcha:" + captchaId;
        String sessionId = null;
        assertTableExists("sys_web_user");

        try {
            jdbcTemplate.update("""
                    INSERT INTO sys_web_user
                        (account, display_name, user_status, password_hash, create_by, update_by, delete_flag)
                    VALUES (?, ?, 'ENABLED', ?, 0, 0, 'NO')
                    """, account, "Codex External Login", passwordEncoder.encode(password));
            redisTemplate.opsForValue().set(captchaKey, "8", TEST_TTL);

            MvcResult login = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "password", password,
                                    "captchaId", captchaId,
                                    "captchaCode", "8")))
                            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                    .csrf()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                            .value(200))
                    .andReturn();

            Cookie sessionCookie = login.getResponse().getCookie("SESSION");
            assertThat(sessionCookie).as("Spring Session cookie should be returned").isNotNull();
            mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .get("/api/auth/me").cookie(sessionCookie))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.account").value(account))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.data.userType").value("WEB"));
            sessionId = new String(Base64.getDecoder().decode(sessionCookie.getValue()), StandardCharsets.UTF_8);
            Session storedSession = sessionRepository.findById(sessionId);
            assertThat(storedSession).isNotNull();
            Object securityContext = storedSession.getAttribute(
                    HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
            assertThat(securityContext).isNotNull();
        } finally {
            redisTemplate.delete(captchaKey);
            loginAttemptService.clear(account);
            if (sessionId != null) {
                sessionRepository.deleteById(sessionId);
            }
            jdbcTemplate.update("DELETE FROM sys_web_user WHERE account = ?", account);
        }

        assertThat(sessionId).isNotNull();
        assertThat(sessionRepository.findById(sessionId)).isNull();
        assertThat(jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM sys_web_user WHERE account = ?", Integer.class, account))
                .isZero();
    }

    @Test
    void persistsAndRemovesOAuthAuthorizationAndCodeIndex() {
        OAuth2Authorization authorization = authorization();
        String code = authorization.getToken(OAuth2AuthorizationCode.class).getToken().getTokenValue();

        try {
            authorizationService.save(authorization);

            assertThat(authorizationService.findById(authorization.getId())).isNotNull();
            assertThat(authorizationService.findByToken(code, new OAuth2TokenType(OAuth2ParameterNames.CODE)))
                    .extracting(OAuth2Authorization::getId)
                    .isEqualTo(authorization.getId());
        } finally {
            authorizationService.remove(authorization);
        }

        assertThat(authorizationService.findById(authorization.getId())).isNull();
        assertThat(authorizationService.findByToken(code, new OAuth2TokenType(OAuth2ParameterNames.CODE))).isNull();
    }

    @Test
    void consumesCaptchaAnswerOnceInRedis() {
        String captchaId = UUID.randomUUID().toString();
        String key = "as:login:captcha:" + captchaId;
        redisTemplate.opsForValue().set(key, "42", TEST_TTL);

        try {
            assertThat(captchaChallengeService.consumeAnswer(captchaId, "42")).isTrue();
            assertThat(captchaChallengeService.consumeAnswer(captchaId, "42")).isFalse();
        } finally {
            redisTemplate.delete(key);
        }
    }

    @Test
    void locksAndClearsUniqueLoginAccountInRedis() {
        String account = "codex-check-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        try {
            for (int failure = 0; failure < 5; failure++) {
                loginAttemptService.recordFailure(account, 5, TEST_TTL);
            }

            assertThat(loginAttemptService.isLocked(account)).isTrue();
        } finally {
            loginAttemptService.clear(account);
        }

        assertThat(loginAttemptService.isLocked(account)).isFalse();
    }

    @Test
    @SuppressWarnings("unchecked")
    void savesAndDeletesSessionInIsolatedRedisNamespace() {
        Session session = sessionRepository.createSession();
        String sessionId = session.getId();
        String marker = UUID.randomUUID().toString();
        session.setAttribute("external-validation-marker", marker);

        try {
            sessionRepository.save(session);
            Session restored = sessionRepository.findById(sessionId);

            assertThat(restored).isNotNull();
            Object restoredMarker = restored.getAttribute("external-validation-marker");
            assertThat(restoredMarker).isEqualTo(marker);
        } finally {
            sessionRepository.deleteById(sessionId);
        }

        assertThat(sessionRepository.findById(sessionId)).isNull();
    }

    @Test
    void dictionaryOptionsUseTypedJsonAndExpireInRedis() {
        assertThat(org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive())
                .as("Redis serialization probe must run outside a transaction").isFalse();
        String code = "SERIALIZE_" + UUID.randomUUID().toString().replace("-", "");
        String key = "capyjara:authorization-server:dictionary:v2:" + code;
        String cacheName = com.capyjara.authorizationserver.service.dictionary.DictionaryCacheService.CACHE_NAME;
        var definition = cacheConfigMap.getByCacheName("default", cacheName);
        com.alicp.jetcache.Cache<String, Object> cache =
                cacheConfigProvider.newContext(dictionaryCacheManager).__createOrGetCache(definition, "default", cacheName);
        var expected = List.of(
                new com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse(
                        "ENABLED", "启用", 1));
        try {
            assertThat(cache.PUT(code, expected).isSuccess()).isTrue();
            assertThat(redisTemplate.opsForValue().get(key)).startsWith("[").contains("启用", "ENABLED", "expireTime");
            assertThat(redisTemplate.getExpire(key)).isBetween(1L, 600L);
            assertThat(cache.get(code)).isEqualTo(expected);
            cache.put(code, List.of());
            assertThat(redisTemplate.opsForValue().get(key)).contains("expireTime");
            assertThat(cache.get(code)).isEqualTo(List.of());
        } finally {
            assertThat(cache.REMOVE(code).isSuccess()).isTrue();
        }
        assertThat(redisTemplate.hasKey(key)).isFalse();
    }

    @Test
    void dictionaryCacheRoundTripInvalidationRollbackAndRename() {
        String code = "CHECK_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
        String renamed = code + "_NEW";
        String key = "capyjara:authorization-server:dictionary:v2:" + code;
        String newKey = "capyjara:authorization-server:dictionary:v2:" + renamed;
        Integer typeId = null;
        var previous = org.springframework.security.core.context.SecurityContextHolder.getContext();
        var context = org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                new com.capyjara.authorizationserver.authentication.WebUserPrincipal(
                        1, "cache-check", null, "Cache check", null, true), null, List.of()));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        try {
            var type = dictionaries.createType(
                    new com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryTypeRequest(
                            code, "Cache validation", null));
            typeId = type.id();
            assertThat(dictionaryQueries.getOptions(List.of(code)).get(code)).isEmpty();
            assertThat(redisTemplate.opsForValue().get(key)).contains("expireTime");

            var value = dictionaries.createValue(type.id(),
                    new com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.CreateDictionaryValueRequest(
                            "FIRST", "First", 1));
            assertThat(redisTemplate.hasKey(key)).isFalse();
            assertThat(dictionaryQueries.getOptions(List.of(code)).get(code)).hasSize(1);
            assertThat(redisTemplate.opsForValue().get(key)).contains("FIRST", "First", "expireTime").startsWith("[");
            assertThat(redisTemplate.getExpire(key)).isBetween(1L, 600L);

            // A direct database change proves a warm query returns the cached DTO.
            jdbcTemplate.update("UPDATE sys_dict_value SET dict_label='Database only' WHERE id=?", value.id());
            assertThat(dictionaryQueries.getOptions(List.of(code)).get(code).getFirst().label()).isEqualTo("First");

            var tx = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
            tx.executeWithoutResult(status -> {
                dictionaries.updateValue(type.id(), value.id(),
                        new com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryValueRequest(
                                "FIRST", "Rollback", 1));
                assertThat(redisTemplate.hasKey(key)).isTrue();
                status.setRollbackOnly();
            });
            assertThat(redisTemplate.hasKey(key)).isTrue();
            assertThat(jdbcTemplate.queryForObject("SELECT dict_label FROM sys_dict_value WHERE id=?",
                    String.class, value.id())).isEqualTo("Database only");

            dictionaries.updateValue(type.id(), value.id(),
                    new com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryValueRequest(
                            "FIRST", "Updated", 1));
            assertThat(redisTemplate.hasKey(key)).isFalse();
            assertThat(dictionaryQueries.getOptions(List.of(code)).get(code).getFirst().label()).isEqualTo("Updated");

            redisTemplate.opsForValue().set(newKey, redisTemplate.opsForValue().get(key), TEST_TTL);
            dictionaries.updateType(type.id(),
                    new com.capyjara.authorizationserver.dto.dictionary.DictionaryRequests.UpdateDictionaryTypeRequest(
                            renamed, "Renamed", null));
            assertThat(redisTemplate.hasKey(key)).isFalse();
            assertThat(redisTemplate.hasKey(newKey)).isFalse();
            org.assertj.core.api.Assertions.assertThatThrownBy(() -> dictionaryQueries.getOptions(List.of(code)))
                    .isInstanceOf(com.capyjara.authorizationserver.exception.dictionary.DictionaryApiException.class);
            assertThat(redisTemplate.hasKey(key)).isFalse();
            assertThat(dictionaryQueries.getOptions(List.of(renamed)).get(renamed)).hasSize(1);

            dictionaries.deleteValue(type.id(), value.id());
            assertThat(redisTemplate.hasKey(newKey)).isFalse();
            assertThat(dictionaryQueries.getOptions(List.of(renamed)).get(renamed)).isEmpty();
            dictionaries.deleteType(type.id());
            assertThat(redisTemplate.hasKey(newKey)).isFalse();
        } finally {
            org.springframework.security.core.context.SecurityContextHolder.setContext(previous);
            redisTemplate.delete(List.of(key, newKey));
            if (typeId != null) {
                jdbcTemplate.update("DELETE FROM sys_dict_value WHERE dict_type_id=?", typeId);
                jdbcTemplate.update("DELETE FROM sys_dict_type WHERE id=?", typeId);
            }
        }
    }

    private static OAuth2Authorization authorization() {
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("codex-external-validation-client")
                .clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://127.0.0.1/callback")
                .scope("openid")
                .build();
        TestPrincipal user = new TestPrincipal();
        UsernamePasswordAuthenticationToken principal = UsernamePasswordAuthenticationToken.authenticated(
                user, null, List.of());
        OAuth2AuthorizationCode code = new OAuth2AuthorizationCode(
                UUID.randomUUID().toString(), Instant.now(), Instant.now().plus(TEST_TTL));

        return OAuth2Authorization.withRegisteredClient(client)
                .id(UUID.randomUUID().toString())
                .principalName("codex-external-validation-user")
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizedScopes(Set.of("openid"))
                .attribute(Principal.class.getName(), principal)
                .token(code)
                .build();
    }

    private void assertTableExists(String tableName) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name = ?",
                Integer.class,
                tableName);
        assertThat(count).as("MySQL table %s should already exist", tableName).isEqualTo(1);
    }

    private record TestPrincipal() implements AuthorizationServerUserPrincipal {
        @Override
        public int userId() {
            return 0;
        }

        @Override
        public UserTypeEnum userType() {
            return UserTypeEnum.WEB;
        }

        @Override
        public String displayName() {
            return "External Validation User";
        }

        @Override
        public String email() {
            return null;
        }
    }
}
