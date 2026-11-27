package com.capyjara.common.web.api;

/** Generic API errors that are shared by backend modules. */
public enum CommonApiErrorCode implements ApiErrorCode {
    UNAUTHENTICATED("UNAUTHENTICATED", 401, "Authentication required"),
    ACCESS_DENIED("ACCESS_DENIED", 403, "Access denied"),
    INVALID_REQUEST("INVALID_REQUEST", 400, "Invalid request"),
    INTERNAL_ERROR("INTERNAL_ERROR", 500, "Internal server error");

    private final String code;
    private final int httpStatus;
    private final String message;

    CommonApiErrorCode(String code, int httpStatus, String message) {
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
