package com.capyjara.authorizationserver.oauth2;

import java.util.List;
import java.security.Principal;

import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.token.JwtEncodingContext;
import org.springframework.security.oauth2.server.authorization.token.OAuth2TokenCustomizer;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;

public class AuthorizationServerTokenCustomizer implements OAuth2TokenCustomizer<JwtEncodingContext> {

    private final String apiAudience;

    public AuthorizationServerTokenCustomizer(String apiAudience) {
        this.apiAudience = apiAudience;
    }

    @Override
    public void customize(JwtEncodingContext context) {
        AuthorizationServerUserPrincipal user = requireContextUserPrincipal(context);
        String subject = user.userType().subjectPrefix() + ":" + user.userId();

        if (OAuth2TokenType.ACCESS_TOKEN.equals(context.getTokenType())) {
            context.getClaims().subject(subject);
            context.getClaims().audience(List.of(apiAudience));
            context.getClaims().claim("user_id", user.userId());
            context.getClaims().claim("user_type", user.userType().name());
            return;
        }

        if (org.springframework.security.oauth2.core.oidc.endpoint.OidcParameterNames.ID_TOKEN
                .equals(context.getTokenType().getValue())) {
            context.getClaims().subject(subject);
            context.getClaims().claim("user_id", user.userId());
            context.getClaims().claim("user_type", user.userType().name());
        }
    }

    public static AuthorizationServerUserPrincipal requireUserPrincipal(Authentication authentication) {
        if (authentication.getPrincipal() instanceof AuthorizationServerUserPrincipal principal) {
            return principal;
        }
        Object principal = authentication.getPrincipal();
        String principalType = principal == null ? "null" : principal.getClass().getName();
        throw new IllegalStateException(
                "Authenticated principal does not implement AuthorizationServerUserPrincipal: " + principalType);
    }

    private static AuthorizationServerUserPrincipal requireContextUserPrincipal(JwtEncodingContext context) {
        OAuth2Authorization authorization = context.getAuthorization();
        if (authorization != null) {
            Object savedPrincipal = authorization.getAttribute(Principal.class.getName());
            if (savedPrincipal instanceof Authentication authentication) {
                return requireUserPrincipal(authentication);
            }
        }
        return requireUserPrincipal(context.getPrincipal());
    }
}
