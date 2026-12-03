package com.capyjara.authorizationserver.authentication;

import org.springframework.security.core.AuthenticationException;

public class CaptchaInvalidException extends AuthenticationException {

    public CaptchaInvalidException() {
        super(AuthenticationApiErrorCodeEnum.CAPTCHA_INVALID.message());
    }
}
