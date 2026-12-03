package com.capyjara.common.security;

/** Implemented by service-specific authenticated principals that can expose the shared user model. */
public interface LoginUserPrincipal {
    LoginUser toLoginUser();
}
