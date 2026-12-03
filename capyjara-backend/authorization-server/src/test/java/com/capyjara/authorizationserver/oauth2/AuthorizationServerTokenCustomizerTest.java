package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;

class AuthorizationServerTokenCustomizerTest {

    private final AuthorizationServerTokenCustomizer customizer = new AuthorizationServerTokenCustomizer("capyjara");

    @Test
    void addsStableIdentityAndSharedAudienceToAccessToken() {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder();
        JwtEncodingContext context = context(claims, OAuth2TokenType.ACCESS_TOKEN);

        customizer.customize(context);

        JwtClaimsSet token = claims.build();
        assertThat(token.getSubject()).isEqualTo("web:42");
        assertThat(token.getAudience()).containsExactly("capyjara");
        assertThat((Integer) token.getClaim("user_id")).isEqualTo(42);
        assertThat((String) token.getClaim("user_type")).isEqualTo("WEB");
    }

    @Test
    void addsIdentityClaimsToIdTokenWithoutReplacingClientAudience() {
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder().audience(List.of("capy-jara-bff"));
        JwtEncodingContext context = context(claims,
                new OAuth2TokenType(org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames.ID_TOKEN));

        customizer.customize(context);

        JwtClaimsSet token = claims.build();
        assertThat(token.getSubject()).isEqualTo("web:42");
        assertThat(token.getAudience()).containsExactly("capy-jara-bff");
        assertThat((Integer) token.getClaim("user_id")).isEqualTo(42);
        assertThat((String) token.getClaim("user_type")).isEqualTo("WEB");
    }

    private static JwtEncodingContext context(JwtClaimsSet.Builder claims, OAuth2TokenType tokenType) {
        var user = new TestUser();
        var authentication = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of());
        return JwtEncodingContext.with(JwsHeader.with(SignatureAlgorithm.RS256), claims)
                .principal(authentication)
                .authorizedScopes(Set.of("openid", "profile", "email"))
                .tokenType(tokenType)
                .build();
    }

    private record TestUser() implements AuthorizationServerUserPrincipal {
        @Override
        public int userId() {
            return 42;
        }

        @Override
        public UserTypeEnum userType() {
            return UserTypeEnum.WEB;
        }

        @Override
        public String displayName() {
            return "Test User";
        }

        @Override
        public String email() {
            return "test@example.com";
        }
    }
}
