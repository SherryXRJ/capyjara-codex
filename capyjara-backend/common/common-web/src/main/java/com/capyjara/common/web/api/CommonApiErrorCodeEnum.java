package com.capyjara.common.web.api;

public enum CommonApiErrorCodeEnum implements ApiErrorCode {
    UNAUTHENTICATED(10002, "请先登录"),
    ACCESS_DENIED(10003, "无权执行此操作"),
    INVALID_REQUEST(10001, "请求参数不合法"),
    INTERNAL_ERROR(500, "服务暂时不可用，请稍后重试");

    private final int code;
    private final String message;

    CommonApiErrorCodeEnum(int code, String message) {
        this.code = code;
        this.message = message;
    }

    @Override
    public int code() {
        return code;
    }

    @Override
    public String message() {
        return message;
    }
}
