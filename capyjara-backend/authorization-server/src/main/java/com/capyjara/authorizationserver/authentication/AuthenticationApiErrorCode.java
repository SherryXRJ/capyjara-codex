package com.capyjara.authorizationserver.authentication;

import com.capyjara.common.web.api.ApiErrorCode;

/** Authentication-specific API errors; these stay in the Authorization Server module. */
public enum AuthenticationApiErrorCode implements ApiErrorCode {
    CAPTCHA_INVALID("CAPTCHA_INVALID", 400, "CAPTCHA is invalid or expired"),
    INVALID_CREDENTIALS("INVALID_CREDENTIALS", 401, "Invalid account or password"),
    ACCOUNT_LOCKED("ACCOUNT_LOCKED", 423, "Account is temporarily unavailable");

    private final String code;
    private final int httpStatus;
    private final String message;

    AuthenticationApiErrorCode(String code, int httpStatus, String message) {
        this.code = code;
        this.httpStatus = httpStatus;
        this.message = message;
    }

    @Override
    public String code() {
        return code;
    }

    @Override
    public int httpStatus() {
        return httpStatus;
    }

    @Override
    public String message() {
        return message;
    }
}
