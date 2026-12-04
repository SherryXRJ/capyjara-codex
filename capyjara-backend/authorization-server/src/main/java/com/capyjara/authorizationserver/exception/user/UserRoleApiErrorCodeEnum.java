package com.capyjara.authorizationserver.exception.user;

import com.capyjara.common.web.api.ApiErrorCode;

public enum UserRoleApiErrorCodeEnum implements ApiErrorCode {
    USER_NOT_FOUND(30001, "用户不存在"),
    INVALID_USER_ROLE(30002, "角色不存在或不属于 Web 用户群体"),
    DUPLICATE_ROLE_SELECTION(30003, "角色选择重复"),
    ROLE_DISABLED(30004, "不能新增分配停用角色");

    private final int code;
    private final String message;

    UserRoleApiErrorCodeEnum(int code, String message) {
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
