package com.capyjara.authorizationserver.authentication;

import org.springframework.security.core.AuthenticationException;

public class InvalidLoginRequestException extends AuthenticationException {

    public InvalidLoginRequestException() {
        super("Login request body is invalid");
    }

    public InvalidLoginRequestException(Throwable cause) {
        super("Login request body is invalid", cause);
    }
}
