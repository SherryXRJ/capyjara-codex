package com.capyjara.authorizationserver.exception.role;

import com.capyjara.common.web.api.ApiErrorCode;

public enum RoleApiErrorCodeEnum implements ApiErrorCode {
    ROLE_NOT_FOUND(41001, "角色不存在"),
    ROLE_CODE_EXISTS(41002, "该用户群体下角色编码已存在"),
    INVALID_MENU_GRANT(41003, "菜单不存在、用户群体不符、已停用或不是页面"),
    INVALID_ACTION_GRANT(41004, "操作不属于该菜单或已失效"),
    DUPLICATE_GRANT(41005, "菜单或操作授权重复"),
    INVALID_MENU_HIERARCHY(41006, "菜单祖先无效、已停用或形成循环");

    private final int code;
    private final String message;
    RoleApiErrorCodeEnum(int code, String message) {
        this.code = code;
        this.message = message;
    }
    public int code() {
        return code;
    }

    public String message() {
        return message;
    }
}
