package com.capyjara.authorizationserver.authentication;

import com.capyjara.common.web.api.ApiErrorCode;

public enum AuthenticationApiErrorCodeEnum implements ApiErrorCode {
    CAPTCHA_INVALID(50001, "验证码错误或已过期，请重新获取"),
    INVALID_CREDENTIALS(50002, "账号或密码错误"),
    ACCOUNT_LOCKED(50003, "账号已锁定，请稍后重试"),
    ACCOUNT_DISABLED(50004, "账号不可用，请联系管理员");

    private final int code;
    private final String message;

    AuthenticationApiErrorCodeEnum(int code, String message) {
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
