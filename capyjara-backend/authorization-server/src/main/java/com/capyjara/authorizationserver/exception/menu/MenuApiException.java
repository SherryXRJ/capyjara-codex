package com.capyjara.authorizationserver.exception.menu;

public class MenuApiException extends RuntimeException {
    private final MenuApiErrorCodeEnum errorCode;

    public MenuApiException(MenuApiErrorCodeEnum errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public MenuApiErrorCodeEnum getErrorCode() {
        return errorCode;
    }
}
