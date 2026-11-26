package com.capyjara.authorizationserver.oauth2;

import java.util.Set;

import org.springframework.security.oauth2.core.oidc.OidcScopes;
import org.springframework.security.oauth2.core.oidc.OidcUserInfo;

public final class AuthorizationServerUserInfoMapper {

    private AuthorizationServerUserInfoMapper() {
    }

    public static OidcUserInfo map(AuthorizationServerUserPrincipal user, Set<String> scopes) {
        String subject = user.userType().subjectPrefix() + ":" + user.userId();
        OidcUserInfo.Builder userInfo = OidcUserInfo.builder().subject(subject);
        if (scopes.contains(OidcScopes.PROFILE) && user.displayName() != null) {
            userInfo.name(user.displayName());
        }
        if (scopes.contains(OidcScopes.EMAIL) && user.email() != null) {
            userInfo.email(user.email());
        }
        return userInfo.build();
    }
}
