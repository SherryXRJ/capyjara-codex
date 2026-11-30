package com.capyjara.authorizationserver.exception.dictionary;

import com.capyjara.common.web.api.ApiErrorCode;

public enum DictionaryApiErrorCode implements ApiErrorCode {
    INVALID_DICTIONARY_CODE("INVALID_DICTIONARY_CODE", 400, "Dictionary codes must use letters, digits, and underscores"),
    DICTIONARY_TYPE_NOT_FOUND("DICTIONARY_TYPE_NOT_FOUND", 404, "Dictionary type was not found"),
    DICTIONARY_VALUE_NOT_FOUND("DICTIONARY_VALUE_NOT_FOUND", 404, "Dictionary value was not found"),
    DICTIONARY_TYPE_CODE_EXISTS("DICTIONARY_TYPE_CODE_EXISTS", 409, "Dictionary type code already exists"),
    DICTIONARY_VALUE_EXISTS("DICTIONARY_VALUE_EXISTS", 409, "Dictionary value already exists in this type"),
    BUILT_IN_DICTIONARY_IMMUTABLE("BUILT_IN_DICTIONARY_IMMUTABLE", 409, "Built-in dictionaries cannot be changed or deleted"),
    DICTIONARY_TYPE_HAS_VALUES("DICTIONARY_TYPE_HAS_VALUES", 409, "Dictionary type still has active values"),
    DICTIONARY_VALUE_IN_USE("DICTIONARY_VALUE_IN_USE", 409, "Dictionary value is referenced by business data");

    private final String code;
    private final int httpStatus;
    private final String message;

    DictionaryApiErrorCode(String code, int httpStatus, String message) {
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
