package com.capyjara.common.web.api;

/** Stable error information used to produce a project API error response. */
public interface ApiErrorCode {

    String code();

    int httpStatus();

    String message();
}
