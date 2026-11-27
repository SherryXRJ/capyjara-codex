package com.capyjara.common.web.api;

/** Common response envelope for project-owned HTTP APIs. */
public record ApiResponse<T>(String code, String message, T data) {

    private static final String SUCCESS_CODE = "OK";
    private static final String SUCCESS_MESSAGE = "Success";

    public static <T> ApiResponse<T> success(T data) {
        return new ApiResponse<>(SUCCESS_CODE, SUCCESS_MESSAGE, data);
    }

    public static ApiResponse<Void> failure(ApiErrorCode errorCode) {
        return new ApiResponse<>(errorCode.code(), errorCode.message(), null);
    }
}
