package com.capyjara.authorizationserver.oauth2;

/**
 * Identity and profile data required by OAuth2/OIDC token customization.
 * The authenticated principal supplied by the user authentication flow must
 * implement this contract before it can receive tokens from this server.
 */
public interface AuthorizationServerUserPrincipal extends java.io.Serializable {

    int userId();

    UserType userType();

    String displayName();

    String email();

    enum UserType {
        WEB("web"),
        CLIENT("client");

        private final String subjectPrefix;

        UserType(String subjectPrefix) {
            this.subjectPrefix = subjectPrefix;
        }

        public String subjectPrefix() {
            return subjectPrefix;
        }
    }
}
