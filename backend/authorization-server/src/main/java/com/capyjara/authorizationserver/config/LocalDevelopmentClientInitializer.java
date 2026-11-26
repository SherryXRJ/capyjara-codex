package com.capyjara.authorizationserver.config;

import java.time.Duration;

import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;

@Configuration
@ConditionalOnProperty(prefix = "authorization-server.local-client", name = "enabled", havingValue = "true")
class LocalDevelopmentClientInitializer {

    @Bean
    ApplicationRunner initializeLocalDevelopmentClient(
            RegisteredClientRepository clients,
            @org.springframework.beans.factory.annotation.Value("${authorization-server.local-client.id:capy-jara-bff}")
            String clientId,
            @org.springframework.beans.factory.annotation.Value("${authorization-server.local-client.secret}")
            String clientSecret,
            @org.springframework.beans.factory.annotation.Value("${authorization-server.local-client.redirect-uri:http://127.0.0.1:8080/login/oauth2/code/capyjara}")
            String redirectUri,
            @org.springframework.beans.factory.annotation.Value("${authorization-server.local-client.access-token-ttl:PT10M}")
            Duration accessTokenTtl,
            @org.springframework.beans.factory.annotation.Value("${authorization-server.local-client.refresh-token-ttl:P14D}")
            Duration refreshTokenTtl) {
        return args -> {
            if (clients.findByClientId(clientId) != null) {
                return;
            }
            if (clientSecret == null || clientSecret.isBlank()) {
                throw new IllegalStateException(
                        "Set AUTHORIZATION_SERVER_LOCAL_CLIENT_SECRET before enabling local client registration");
            }
            RegisteredClient client = RegisteredClient.withId(java.util.UUID.randomUUID().toString())
                    .clientId(clientId)
                    .clientName("Capyjara local BFF")
                    .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                    .clientSecret(new BCryptPasswordEncoder().encode(clientSecret))
                    .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                    .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                    .redirectUri(redirectUri)
                    .scope(OidcScopes.OPENID)
                    .scope(OidcScopes.PROFILE)
                    .scope(OidcScopes.EMAIL)
                    .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(false).build())
                    .tokenSettings(TokenSettings.builder()
                            .accessTokenTimeToLive(accessTokenTtl)
                            .refreshTokenTimeToLive(refreshTokenTtl)
                            .reuseRefreshTokens(true)
                            .build())
                    .build();
            clients.save(client);
        };
    }
}
