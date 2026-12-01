package com.capyjara.common.web.api;

/** Stable error information used to produce a project API error response. */
public interface ApiErrorCode {

    int code();

    String message();
}
