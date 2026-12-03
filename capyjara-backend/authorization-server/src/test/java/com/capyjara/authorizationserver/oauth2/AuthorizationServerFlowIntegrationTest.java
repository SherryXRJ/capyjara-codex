package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import javax.sql.DataSource;

import com.nimbusds.jwt.SignedJWT;
import com.capyjara.authorizationserver.authentication.CaptchaChallengeService;
import com.capyjara.authorizationserver.authentication.RedisLoginAttemptService;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.OAuth2Token;
import org.springframework.security.oauth2.core.endpoint.OAuth2ParameterNames;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.OidcIdToken;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationCode;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.session.MapSession;
import org.springframework.session.MapSessionRepository;
import org.springframework.session.SessionRepository;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:authorization-flow;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "authorization-server.issuer=http://localhost:9000",
        "authorization-server.local-client.enabled=false",
        "authorization-server.dictionary.warmup-enabled=false"
})
@AutoConfigureMockMvc
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
@Import(AuthorizationServerFlowIntegrationTest.TestUserConfiguration.class)
class AuthorizationServerFlowIntegrationTest {

    private static final String CLIENT_ID = "flow-test-client";
    private static final String CLIENT_SECRET = "flow-test-secret";
    private static final String CLIENT_DATABASE_ID = "flow-test-client-database-id";
    private static final String REDIRECT_URI = "http://127.0.0.1:8080/callback";
    private static final String CODE_VERIFIER = "dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private RegisteredClientRepository registeredClientRepository;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockitoBean
    private OAuth2AuthorizationService authorizationService;

    @MockitoBean
    private OAuth2AuthorizationConsentService authorizationConsentService;

    @MockitoBean
    private CaptchaChallengeService captchaChallengeService;

    @MockitoBean
    private RedisLoginAttemptService loginAttemptService;

    @MockitoBean
    private com.capyjara.authorizationserver.service.dictionary.DictionaryQueryService dictionaryQueryService;

    private final Map<String, OAuth2Authorization> authorizations = new ConcurrentHashMap<>();
    private final RegisteredClient client = createClient();
    private final TestUser testUser = new TestUser();

    @BeforeAll
    void createIsolatedProtocolSchema() {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/schema/oauth2-registered-client-schema.sql"),
                new ClassPathResource("db/schema/oauth2-authorization-consent-schema.sql"))
                .execute(dataSource);
    }

    @BeforeEach
    void configureProtocolStores() {
        authorizations.clear();
        when(captchaChallengeService.consumeAnswer("test-captcha", "8")).thenReturn(true);
        when(loginAttemptService.isLocked(anyString())).thenReturn(false);
        if (registeredClientRepository.findById(CLIENT_DATABASE_ID) == null) {
            registeredClientRepository.save(client);
        }
        doAnswer(invocation -> {
            OAuth2Authorization authorization = invocation.getArgument(0);
            authorizations.put(authorization.getId(), authorization);
            return null;
        }).when(authorizationService).save(any(OAuth2Authorization.class));
        when(authorizationService.findById(anyString()))
                .thenAnswer(invocation -> authorizations.get(invocation.getArgument(0)));
        when(authorizationService.findByToken(anyString(), any()))
                .thenAnswer(invocation -> findAuthorization(invocation.getArgument(0), invocation.getArgument(1)));
        doAnswer(invocation -> {
            OAuth2Authorization authorization = invocation.getArgument(0);
            if (authorization != null) {
                authorizations.remove(authorization.getId());
            }
            return null;
        }).when(authorizationService).remove(any());
    }

    @Test
    void completesAuthorizationCodePkceOidcUserInfoRefreshAndRevocation() throws Exception {
        String verifier = CODE_VERIFIER;
        String challenge = codeChallenge(verifier);
        String authorizationCode = requestAuthorizationCode(challenge, "S256");

        JsonNode tokenResponse = exchangeAuthorizationCode(authorizationCode, verifier, status().isOk());
        String accessToken = tokenResponse.path("access_token").asText();
        String refreshToken = tokenResponse.path("refresh_token").asText();
        String idToken = tokenResponse.path("id_token").asText();
        var accessClaims = SignedJWT.parse(accessToken).getJWTClaimsSet();
        var idClaims = SignedJWT.parse(idToken).getJWTClaimsSet();

        org.assertj.core.api.Assertions.assertThat(accessClaims.getSubject()).isEqualTo("web:73");
        org.assertj.core.api.Assertions.assertThat(accessClaims.getAudience()).containsExactly("capyjara");
        org.assertj.core.api.Assertions.assertThat(accessClaims.getIntegerClaim("user_id")).isEqualTo(73);
        org.assertj.core.api.Assertions.assertThat(accessClaims.getStringClaim("user_type")).isEqualTo("WEB");
        org.assertj.core.api.Assertions.assertThat(Duration.between(
                        accessClaims.getIssueTime().toInstant(), accessClaims.getExpirationTime().toInstant()))
                .isEqualTo(Duration.ofMinutes(10));
        org.assertj.core.api.Assertions.assertThat(idClaims.getSubject()).isEqualTo("web:73");
        org.assertj.core.api.Assertions.assertThat(idClaims.getAudience()).containsExactly(CLIENT_ID);
        org.assertj.core.api.Assertions.assertThat(idClaims.getIntegerClaim("user_id")).isEqualTo(73);
        org.assertj.core.api.Assertions.assertThat(idClaims.getStringClaim("user_type")).isEqualTo("WEB");
        org.assertj.core.api.Assertions.assertThat(idClaims.getDateClaim("auth_time")).isNotNull();
        OAuth2Authorization issuedAuthorization = authorizations.values().iterator().next();
        org.assertj.core.api.Assertions.assertThat(Duration.between(
                        issuedAuthorization.getRefreshToken().getToken().getIssuedAt(),
                        issuedAuthorization.getRefreshToken().getToken().getExpiresAt()))
                .isEqualTo(Duration.ofDays(14));

        mockMvc.perform(get("/userinfo").header("Authorization", "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sub").value("web:73"))
                .andExpect(jsonPath("$.name").value("Flow Test User"))
                .andExpect(jsonPath("$.email").value("flow-test@example.com"));

        MvcResult refreshResult = mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.REFRESH_TOKEN.getValue())
                        .param(OAuth2ParameterNames.REFRESH_TOKEN, refreshToken))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode refreshed = objectMapper.readTree(refreshResult.getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(refreshed.path("access_token").asText()).isNotBlank();
        org.assertj.core.api.Assertions.assertThat(refreshed.path("refresh_token").asText()).isEqualTo(refreshToken);

        mockMvc.perform(post("/oauth2/revoke")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.TOKEN, refreshToken)
                        .param(OAuth2ParameterNames.TOKEN_TYPE_HINT, OAuth2TokenType.REFRESH_TOKEN.getValue()))
                .andExpect(status().isOk());

        mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.REFRESH_TOKEN.getValue())
                        .param(OAuth2ParameterNames.REFRESH_TOKEN, refreshToken))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                        .param(OAuth2ParameterNames.CODE, authorizationCode)
                        .param(OAuth2ParameterNames.REDIRECT_URI, REDIRECT_URI)
                        .param("code_verifier", verifier))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAuthorizationRequestWithoutPkceChallenge() throws Exception {
        MockHttpSession session = authenticateTestUser();
        MvcResult result = mockMvc.perform(get("/oauth2/authorize")
                        .queryParams(authorizationParameters(null, null))
                        .session(session))
                .andReturn();

        org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus())
                .withFailMessage("Unexpected authorization response: %s %s",
                        result.getResponse().getStatus(), result.getResponse().getContentAsString())
                .isBetween(300, 399);
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getRedirectedUrl())
                .contains("error=invalid_request");
    }

    @Test
    void rejectsAuthorizationCodeWithIncorrectPkceVerifier() throws Exception {
        String code = requestAuthorizationCode(codeChallenge(CODE_VERIFIER), "S256");
        mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                        .param(OAuth2ParameterNames.CODE, code)
                        .param(OAuth2ParameterNames.REDIRECT_URI, REDIRECT_URI)
                        .param("code_verifier", "invalid-verifier-invalid-verifier-invalid-verifier"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsAuthorizationCodeWithoutPkceVerifier() throws Exception {
        String code = requestAuthorizationCode(codeChallenge(CODE_VERIFIER), "S256");
        mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                        .param(OAuth2ParameterNames.CODE, code)
                        .param(OAuth2ParameterNames.REDIRECT_URI, REDIRECT_URI))
                .andExpect(status().isBadRequest());
    }

    @Test
    void rejectsInvalidCaptchaWithoutCountingPasswordFailure() throws Exception {
        when(captchaChallengeService.consumeAnswer("test-captcha", "0")).thenReturn(false);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", testUser.getUsername(),
                                "password", "flow-test-password",
                                "captchaId", "test-captcha",
                                "captchaCode", "0")))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50001))
                .andExpect(jsonPath("$.data").doesNotExist());

        verify(loginAttemptService, never()).recordFailure(anyString(), any(Integer.class), any(Duration.class));
    }

    @Test
    void recordsInvalidPasswordFailure() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", testUser.getUsername(),
                                "password", "wrong-password",
                                "captchaId", "test-captcha",
                                "captchaCode", "8")))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50002));

        verify(loginAttemptService).recordFailure(testUser.getUsername(), 5, Duration.ofMinutes(30));
    }

    @Test
    void returnsLockedErrorBeforeCheckingPassword() throws Exception {
        when(loginAttemptService.isLocked(testUser.getUsername())).thenReturn(true);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", testUser.getUsername(),
                                "password", "flow-test-password",
                                "captchaId", "test-captcha",
                                "captchaCode", "8")))
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(50003));

        verify(loginAttemptService, never()).recordFailure(anyString(), any(Integer.class), any(Duration.class));
    }

    @Test
    void malformedLoginJsonReturnsInvalidRequest() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{invalid-json")
                        .with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10001));
    }

    @Test
    void logoutInvalidatesAuthenticatedSession() throws Exception {
        MockHttpSession session = authenticateTestUser();

        mockMvc.perform(post("/api/auth/logout").with(csrf()).session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
    }

    @Test
    void securityResponsesKeepHttpStatusAndNumericCode() throws Exception {
        mockMvc.perform(get("/api/admin/dictionaries"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(10002));
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value(10003));
    }

    @Test
    void loginStorageFailureReturnsSystemError() throws Exception {
        when(loginAttemptService.isLocked(anyString()))
                .thenThrow(new org.springframework.dao.DataAccessResourceFailureException("test storage failure"));
        performLogin("flow-test-user", "flow-test-password", 500, 500);
    }

    @Test
    void disabledAccountIsReportedOnlyAfterPasswordMatches() throws Exception {
        performLogin("disabled-user", "wrong-password", 200, 50002);
        performLogin("disabled-user", "flow-test-password", 200, 50004);
    }

    @Test
    void missingAccountReturnsInvalidRequestWithoutConsumingCaptcha() throws Exception {
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"test\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10001));
        verify(captchaChallengeService, never()).consumeAnswer(any(), any());
    }

    @Test
    void businessValidationReturnsHttp200WithNumericCode() throws Exception {
        mockMvc.perform(post("/api/admin/dictionaries")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(testUser))
                        .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10001));
    }

    private void performLogin(String account, String password, int httpStatus, int code) throws Exception {
        mockMvc.perform(post("/api/auth/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", account, "password", password,
                                "captchaId", "test-captcha", "captchaCode", "8"))))
                .andExpect(status().is(httpStatus))
                .andExpect(jsonPath("$.code").isNumber())
                .andExpect(jsonPath("$.code").value(code));
    }

    @Test
    void dictionaryOptionsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/dictionaries").param("codes", "STATUS"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(10002));
    }

    @Test
    void dictionaryOptionsReturnGroupedValuesWithoutBrowserCaching() throws Exception {
        when(dictionaryQueryService.getOptions(List.of("STATUS", "USER_TYPE")))
                .thenReturn(Map.of("STATUS", List.of(
                        new com.capyjara.authorizationserver.dto.dictionary.DictionaryResponses.DictionaryOptionResponse(
                                "ENABLED", "启用", 1)), "USER_TYPE", List.of()));
        mockMvc.perform(get("/api/dictionaries").param("codes", "STATUS,USER_TYPE")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(testUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.STATUS[0].value").value("ENABLED"))
                .andExpect(jsonPath("$.data.STATUS[0].label").value("启用"))
                .andExpect(jsonPath("$.data.USER_TYPE").isEmpty())
                .andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers
                        .header().string("Cache-Control", "no-store"));
    }

    @Test
    void dictionaryOptionsRejectInvalidOrMissingCodes() throws Exception {
        for (String codes : List.of("", "bad-code", "STATUS,,USER_TYPE")) {
            mockMvc.perform(get("/api/dictionaries").param("codes", codes)
                            .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(testUser)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(10001));
        }
        mockMvc.perform(get("/api/dictionaries")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(testUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(10001));
    }

    private String requestAuthorizationCode(String challenge, String challengeMethod) throws Exception {
        MockHttpSession session = authenticateTestUser();
        MvcResult result = mockMvc.perform(get("/oauth2/authorize")
                        .queryParams(authorizationParameters(challenge, challengeMethod))
                        .session(session))
                .andReturn();
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getStatus())
                .withFailMessage("Unexpected authorization response: %s %s",
                        result.getResponse().getStatus(), result.getResponse().getContentAsString())
                .isBetween(300, 399);
        URI redirect = URI.create(result.getResponse().getRedirectedUrl());
        MultiValueMap<String, String> query = org.springframework.web.util.UriComponentsBuilder.fromUri(redirect)
                .build().getQueryParams();
        org.assertj.core.api.Assertions.assertThat(query.getFirst("error")).isNull();
        return query.getFirst(OAuth2ParameterNames.CODE);
    }

    private JsonNode exchangeAuthorizationCode(
            String code, String verifier, org.springframework.test.web.servlet.ResultMatcher expectedStatus) throws Exception {
        MvcResult result = mockMvc.perform(post("/oauth2/token")
                        .with(org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic(
                                CLIENT_ID, CLIENT_SECRET))
                        .param(OAuth2ParameterNames.GRANT_TYPE, AuthorizationGrantType.AUTHORIZATION_CODE.getValue())
                        .param(OAuth2ParameterNames.CODE, code)
                        .param(OAuth2ParameterNames.REDIRECT_URI, REDIRECT_URI)
                        .param("code_verifier", verifier))
                .andExpect(expectedStatus)
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private MultiValueMap<String, String> authorizationParameters(String challenge, String challengeMethod) {
        MultiValueMap<String, String> parameters = new LinkedMultiValueMap<>();
        parameters.add(OAuth2ParameterNames.RESPONSE_TYPE, OAuth2ParameterNames.CODE);
        parameters.add(OAuth2ParameterNames.CLIENT_ID, CLIENT_ID);
        parameters.add(OAuth2ParameterNames.REDIRECT_URI, REDIRECT_URI);
        parameters.add(OAuth2ParameterNames.SCOPE, String.join(" ", OidcScopes.OPENID, OidcScopes.PROFILE, OidcScopes.EMAIL));
        parameters.add(OAuth2ParameterNames.STATE, "state-flow-test");
        if (challenge != null) {
            parameters.add("code_challenge", challenge);
            parameters.add("code_challenge_method", challengeMethod);
        }
        return parameters;
    }

    @Test
    void currentUserRequiresLoginAndMapsSessionPrincipal() throws Exception {
        mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        var principal = new com.capyjara.authorizationserver.authentication.WebUserPrincipal(
                testUser.userId(), testUser.getUsername(), null, testUser.displayName(), testUser.email(), true);
        mockMvc.perform(get("/api/auth/me").with(
                org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(testUser.userId()))
                .andExpect(jsonPath("$.data.userType").value("WEB"))
                .andExpect(jsonPath("$.data.account").value(testUser.getUsername()))
                .andExpect(jsonPath("$.data.permissions").isEmpty())
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    private MockHttpSession authenticateTestUser() throws Exception {
        MockHttpSession session = new MockHttpSession();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "account", testUser.getUsername(),
                                "password", "flow-test-password",
                                "captchaId", "test-captcha",
                                "captchaCode", "8")))
                        .with(csrf())
                        .session(session))
                .andExpect(status().isOk())
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    private OAuth2Authorization findAuthorization(String tokenValue, OAuth2TokenType tokenType) {
        if (tokenType == null) {
            return authorizations.values().stream()
                    .filter(authorization -> Set.of(OAuth2TokenType.ACCESS_TOKEN, OAuth2TokenType.REFRESH_TOKEN)
                            .stream().anyMatch(type -> tokenValue.equals(tokenValue(authorization, type))))
                    .findFirst()
                    .orElse(null);
        }
        return authorizations.values().stream()
                .filter(authorization -> tokenValue.equals(tokenValue(authorization, tokenType)))
                .findFirst()
                .orElse(null);
    }

    private static String tokenValue(OAuth2Authorization authorization, OAuth2TokenType tokenType) {
        OAuth2Token token = switch (tokenType.getValue()) {
            case OAuth2ParameterNames.CODE -> authorization.getToken(OAuth2AuthorizationCode.class).getToken();
            case "access_token" -> authorization.getAccessToken().getToken();
            case "refresh_token" -> authorization.getRefreshToken() == null
                    ? null : authorization.getRefreshToken().getToken();
            case "id_token" -> authorization.getToken(OidcIdToken.class) == null
                    ? null : authorization.getToken(OidcIdToken.class).getToken();
            default -> null;
        };
        return token == null ? null : token.getTokenValue();
    }

    private static String codeChallenge(String verifier) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII));
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest);
    }

    private static RegisteredClient createClient() {
        return RegisteredClient.withId(CLIENT_DATABASE_ID)
                .clientId(CLIENT_ID)
                .clientSecret(new BCryptPasswordEncoder().encode(CLIENT_SECRET))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUri(REDIRECT_URI)
                .scope(OidcScopes.OPENID)
                .scope(OidcScopes.PROFILE)
                .scope(OidcScopes.EMAIL)
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(false).build())
                .tokenSettings(TokenSettings.builder()
                        .accessTokenTimeToLive(Duration.ofMinutes(10))
                        .refreshTokenTimeToLive(Duration.ofDays(14))
                        .reuseRefreshTokens(true)
                        .build())
                .build();
    }

    private static final class TestUser implements UserDetails, AuthorizationServerUserPrincipal {
        private static final String PASSWORD_HASH = new BCryptPasswordEncoder().encode("flow-test-password");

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
            return "Flow Test User";
        }

        @Override
        public String email() {
            return "flow-test@example.com";
        }

        @Override
        public Set<? extends GrantedAuthority> getAuthorities() {
            return Set.of(new SimpleGrantedAuthority("ROLE_USER"),
                    FactorGrantedAuthority.withAuthority(FactorGrantedAuthority.PASSWORD_AUTHORITY)
                            .issuedAt(Instant.now()).build());
        }

        @Override
        public String getPassword() {
            return PASSWORD_HASH;
        }

        @Override
        public String getUsername() {
            return "flow-test-user";
        }

        @Override
        public boolean isAccountNonExpired() {
            return true;
        }

        @Override
        public boolean isAccountNonLocked() {
            return true;
        }

        @Override
        public boolean isCredentialsNonExpired() {
            return true;
        }

        @Override
        public boolean isEnabled() {
            return true;
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestUserConfiguration {

        @Bean
        SessionRepository<MapSession> flowTestSessionRepository() {
            return new MapSessionRepository(new ConcurrentHashMap<>());
        }

        @Bean
        @Primary
        UserDetailsService flowTestUserDetailsService() {
            return username -> {
                if ("disabled-user".equals(username)) {
                    return org.springframework.security.core.userdetails.User.withUsername(username)
                            .password(TestUser.PASSWORD_HASH).disabled(true).authorities("ROLE_USER").build();
                }
                return new TestUser();
            };
        }
    }
}
