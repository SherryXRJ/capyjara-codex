package com.capyjara.authorizationserver.exception.dictionary;

import com.capyjara.common.web.api.ApiErrorCode;

public enum DictionaryApiErrorCodeEnum implements ApiErrorCode {
    INVALID_DICTIONARY_CODE(20001, "字典编码须以英文字母开头，且仅包含英文字母、数字和下划线"),
    DICTIONARY_TYPE_NOT_FOUND(20002, "字典类型不存在"),
    DICTIONARY_VALUE_NOT_FOUND(20003, "字典值不存在"),
    DICTIONARY_TYPE_CODE_EXISTS(20004, "字典类型编码已存在"),
    DICTIONARY_VALUE_EXISTS(20005, "该类型下的字典值编码已存在"),
    BUILT_IN_DICTIONARY_IMMUTABLE(20006, "系统内置字典不允许修改或删除"),
    DICTIONARY_TYPE_HAS_VALUES(20007, "字典类型仍包含有效字典值"),
    DICTIONARY_VALUE_IN_USE(20008, "字典值已被业务数据引用");

    private final int code;
    private final String message;

    DictionaryApiErrorCodeEnum(int code, String message) {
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
