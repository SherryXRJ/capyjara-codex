package com.capyjara.authorizationserver.exception.menu;

import com.capyjara.common.web.api.ApiErrorCode;

public enum MenuApiErrorCodeEnum implements ApiErrorCode {
    MENU_NOT_FOUND(40001, "菜单不存在"),
    INVALID_PARENT(40002, "上级菜单必须是同用户群体的有效目录，且不能形成循环"),
    MENU_CODE_OR_PREFIX_EXISTS(40003, "菜单编码或权限前缀已存在"),
    INVALID_MENU_FIELDS(40004, "菜单字段不符合目录或页面规则"),
    MENU_HAS_CHILDREN(40005, "存在子菜单，不能删除"),
    MENU_GRANTED_TO_ROLE(40006, "菜单已授予角色，不能删除"),
    INVALID_ACTION_SELECTION(40007, "操作不存在或操作选择重复"),
    MENU_HAS_ACTIONS(40008, "菜单已配置操作，不能清空权限前缀");

    private final int code;
    private final String message;

    MenuApiErrorCodeEnum(int code, String message) {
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
