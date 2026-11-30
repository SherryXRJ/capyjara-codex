package com.capyjara.authorizationserver.exception.dictionary;

public class DictionaryApiException extends RuntimeException {

    private final DictionaryApiErrorCode errorCode;

    public DictionaryApiException(DictionaryApiErrorCode errorCode) {
        super(errorCode.message());
        this.errorCode = errorCode;
    }

    public DictionaryApiErrorCode getErrorCode() {
        return errorCode;
    }
}
