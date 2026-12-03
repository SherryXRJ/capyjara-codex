package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.core.oidc.OidcScopes;

class AuthorizationServerUserInfoMapperTest {

    private final AuthorizationServerUserPrincipal user = new TestUser();

    @Test
    void returnsOnlyClaimsAllowedByAuthorizedScopes() {
        var userInfo = AuthorizationServerUserInfoMapper.map(user, Set.of(OidcScopes.OPENID, OidcScopes.PROFILE));

        assertThat(userInfo.getClaims()).containsEntry("sub", "web:42").containsEntry("name", "Test User")
                .doesNotContainKey("email");
    }

    @Test
    void returnsEmailOnlyWhenEmailScopeWasGranted() {
        var userInfo = AuthorizationServerUserInfoMapper.map(user, Set.of(OidcScopes.OPENID, OidcScopes.EMAIL));

        assertThat(userInfo.getClaims()).containsEntry("sub", "web:42").containsEntry("email", "test@example.com")
                .doesNotContainKey("name");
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
