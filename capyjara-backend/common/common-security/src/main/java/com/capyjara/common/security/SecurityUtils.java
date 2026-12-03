package com.capyjara.common.security;

import java.util.Optional;

import com.capyjara.common.core.enums.UserTypeEnum;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

public final class SecurityUtils {

    private SecurityUtils() {}

    public static Optional<LoginUser> findLoginUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof org.springframework.security.authentication.AnonymousAuthenticationToken) {
            return Optional.empty();
        }
        Object principal = authentication.getPrincipal();
        if (principal instanceof LoginUserPrincipal loginUserPrincipal) {
            return Optional.of(loginUserPrincipal.toLoginUser());
        }
        if (principal instanceof LoginUser loginUser) {
            return Optional.of(loginUser);
        }
        throw new IllegalStateException("Authenticated principal does not support LoginUser");
    }

    public static LoginUser requireLoginUser() {
        return findLoginUser().orElseThrow(() ->
                new AuthenticationCredentialsNotFoundException("No supported authenticated user is available"));
    }

    /** Require an authenticated Web administration user. */
    public static LoginUser requireWebLoginUser() {
        LoginUser user = requireLoginUser();
        if (!UserTypeEnum.WEB.code().equals(user.userType())) {
            throw new org.springframework.security.access.AccessDeniedException("User type is not allowed");
        }
        return user;
    }
}
