package com.capyjara.authorizationserver.exception.permission;

import com.capyjara.common.web.api.ApiErrorCode;

public enum PermissionActionApiErrorCodeEnum implements ApiErrorCode {
    INVALID_ACTION_CODE(21001, "操作编码格式不正确"),
    ACTION_NOT_FOUND(21002, "权限操作不存在"),
    ACTION_CODE_EXISTS(21003, "操作编码已存在"),
    BUILT_IN_ACTION_IMMUTABLE(21004, "系统内置操作不允许修改或删除"),
    ACTION_IN_USE(21005, "操作已被菜单引用，不能删除");

    private final int code;
    private final String message;

    PermissionActionApiErrorCodeEnum(int code, String message) {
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
