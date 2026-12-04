package com.capyjara.authorizationserver.exception.role;

public class RoleApiException extends RuntimeException {
    private final RoleApiErrorCodeEnum errorCode;
    public RoleApiException(RoleApiErrorCodeEnum errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public RoleApiErrorCodeEnum getErrorCode() {
        return errorCode;
    }
}
