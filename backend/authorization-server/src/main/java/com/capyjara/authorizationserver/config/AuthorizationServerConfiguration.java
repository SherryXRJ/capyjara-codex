package com.capyjara.authorizationserver.config;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Principal;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.UUID;

import com.capyjara.authorizationserver.oauth2.AuthorizationServerTokenCustomizer;
import com.capyjara.authorizationserver.oauth2.AuthorizationServerUserPrincipal;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.security.core.Authentication;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.client.JdbcRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;
import org.springframework.security.oauth2.server.authorization.oidc.authentication.OidcUserInfoAuthenticationContext;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;

@Configuration
public class AuthorizationServerConfiguration {

    @Bean
    RegisteredClientRepository registeredClientRepository(JdbcTemplate jdbcTemplate) {
        return new JdbcRegisteredClientRepository(jdbcTemplate);
    }

    @Bean
    OAuth2AuthorizationConsentService authorizationConsentService(
            JdbcTemplate jdbcTemplate, RegisteredClientRepository registeredClientRepository) {
        return new JdbcOAuth2AuthorizationConsentService(jdbcTemplate, registeredClientRepository);
    }

    @Bean
    @Order(1)
    SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        OAuth2AuthorizationServerConfigurer authorizationServerConfigurer =
                new OAuth2AuthorizationServerConfigurer();

        http.securityMatcher(authorizationServerConfigurer.getEndpointsMatcher())
                .with(authorizationServerConfigurer, authorizationServer -> authorizationServer
                        .oidc(oidc -> oidc.userInfoEndpoint(userInfo -> userInfo
                                .userInfoMapper(AuthorizationServerConfiguration::mapUserInfo))))
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")));

        return http.build();
    }

    @Bean
    OAuth2TokenCustomizer<JwtEncodingContext> tokenCustomizer(
            @Value("${authorization-server.api-audience:capyjara}") String apiAudience) {
        return new AuthorizationServerTokenCustomizer(apiAudience);
    }

    private static OidcUserInfo mapUserInfo(OidcUserInfoAuthenticationContext context) {
        Object savedPrincipal = context.getAuthorization().getAttribute(Principal.class.getName());
        if (!(savedPrincipal instanceof Authentication authentication)) {
            throw new IllegalStateException("OAuth2 authorization does not contain an authenticated principal");
        }
        AuthorizationServerUserPrincipal user = AuthorizationServerTokenCustomizer.requireUserPrincipal(authentication);
        return com.capyjara.authorizationserver.oauth2.AuthorizationServerUserInfoMapper.map(
                user, context.getAuthorization().getAuthorizedScopes());
    }

    @Bean
    @Order(2)
    SecurityFilterChain applicationSecurityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(authorize -> authorize.anyRequest().permitAll())
                .formLogin(Customizer.withDefaults());
        return http.build();
    }

    @Bean
    JWKSource<SecurityContext> jwkSource(
            @Value("${authorization-server.signing-key.path:}") String keyStorePath,
            @Value("${authorization-server.signing-key.password:}") String keyStorePassword,
            @Value("${authorization-server.signing-key.alias:}") String configuredAlias,
            @Value("${authorization-server.local-client.enabled:false}") boolean localClientEnabled) throws Exception {
        RSAKey rsaKey;
        if (keyStorePath != null && !keyStorePath.isBlank()) {
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            try (var input = Files.newInputStream(Path.of(keyStorePath))) {
                keyStore.load(input, keyStorePassword.toCharArray());
            }
            String alias = configuredAlias;
            if (alias == null || alias.isBlank()) {
                Enumeration<String> aliases = keyStore.aliases();
                while (aliases.hasMoreElements()) {
                    String candidate = aliases.nextElement();
                    if (keyStore.isKeyEntry(candidate)) {
                        alias = candidate;
                        break;
                    }
                }
            }
            if (alias == null || !keyStore.isKeyEntry(alias)) {
                throw new IllegalStateException("No private key entry found in configured PKCS#12 keystore");
            }
            PrivateKey privateKey = (PrivateKey) keyStore.getKey(alias, keyStorePassword.toCharArray());
            var certificate = keyStore.getCertificate(alias);
            if (!(privateKey instanceof RSAPrivateKey rsaPrivateKey)
                    || !(certificate.getPublicKey() instanceof RSAPublicKey rsaPublicKey)) {
                throw new IllegalStateException("Configured signing key must be an RSA key pair");
            }
            rsaKey = new RSAKey.Builder(rsaPublicKey)
                    .privateKey(rsaPrivateKey)
                    .keyID(alias)
                    .build();
        } else {
            if (localClientEnabled) {
                throw new IllegalStateException(
                        "Set AUTHORIZATION_SERVER_KEYSTORE_PATH before enabling the local OAuth2 client");
            }
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            KeyPair keyPair = keyPairGenerator.generateKeyPair();
            rsaKey = new RSAKey.Builder((RSAPublicKey) keyPair.getPublic())
                    .privateKey((RSAPrivateKey) keyPair.getPrivate())
                    .keyID(UUID.randomUUID().toString())
                    .build();
        }
        JWKSet jwkSet = new JWKSet(rsaKey);
        return (selector, context) -> selector.select(jwkSet);
    }

    @Bean
    org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings authorizationServerSettings(
            @Value("${authorization-server.issuer:http://localhost:9000}") String issuer) {
        return org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings.builder()
                .issuer(issuer)
                .build();
    }
}
