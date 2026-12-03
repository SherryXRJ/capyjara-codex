package com.capyjara.authorizationserver.exception.dictionary;

public class DictionaryApiException extends RuntimeException {

    private final DictionaryApiErrorCodeEnum errorCode;

    public DictionaryApiException(DictionaryApiErrorCodeEnum errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public DictionaryApiErrorCodeEnum getErrorCode() {
        return errorCode;
    }
}
