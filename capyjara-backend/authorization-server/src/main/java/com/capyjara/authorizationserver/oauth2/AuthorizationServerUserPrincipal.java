package com.capyjara.authorizationserver.oauth2;

import com.capyjara.common.core.enums.UserTypeEnum;

/**
 * Identity and profile data required by OAuth2/OIDC token customization.
 * The authenticated principal supplied by the user authentication flow must
 * implement this contract before it can receive tokens from this server.
 */
public interface AuthorizationServerUserPrincipal extends java.io.Serializable {

    int userId();

    UserTypeEnum userType();

    String displayName();

    String email();

}
