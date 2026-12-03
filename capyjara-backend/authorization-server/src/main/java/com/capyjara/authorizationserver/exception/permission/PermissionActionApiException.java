package com.capyjara.authorizationserver.exception.permission;

public class PermissionActionApiException extends RuntimeException {

    private final PermissionActionApiErrorCodeEnum errorCode;

    public PermissionActionApiException(PermissionActionApiErrorCodeEnum errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public PermissionActionApiErrorCodeEnum getErrorCode() {
        return errorCode;
    }
}
