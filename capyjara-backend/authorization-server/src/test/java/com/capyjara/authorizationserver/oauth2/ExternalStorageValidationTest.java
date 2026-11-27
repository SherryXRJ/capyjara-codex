package com.capyjara.authorizationserver.oauth2;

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
            redisTemplate.opsForValue().set(captchaKey, "42", TEST_TTL);

            MvcResult login = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                            .post("/api/auth/login")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(objectMapper.writeValueAsString(Map.of(
                                    "account", account,
                                    "password", password,
                                    "captchaId", captchaId,
                                    "captchaCode", "42")))
                            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors
                                    .csrf()))
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.status().isOk())
                    .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.code")
                            .value("OK"))
                    .andReturn();

            Cookie sessionCookie = login.getResponse().getCookie("SESSION");
            assertThat(sessionCookie).as("Spring Session cookie should be returned").isNotNull();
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
        public UserType userType() {
            return UserType.WEB;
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
