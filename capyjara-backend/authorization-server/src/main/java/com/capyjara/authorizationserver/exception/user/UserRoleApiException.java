package com.capyjara.authorizationserver.exception.user;

public class UserRoleApiException extends RuntimeException {
    private final UserRoleApiErrorCodeEnum errorCode;

    public UserRoleApiException(UserRoleApiErrorCodeEnum errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public UserRoleApiErrorCodeEnum getErrorCode() {
        return errorCode;
    }
}
