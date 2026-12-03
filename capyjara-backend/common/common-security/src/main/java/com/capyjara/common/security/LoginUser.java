package com.capyjara.common.security;

import java.util.Set;

/** Application-neutral view of the authenticated human or service user. */
public record LoginUser(
        int userId,
        String userType,
        String account,
        String displayName,
        String email,
        Set<String> roleCodes,
        Set<String> permissions) {

    public LoginUser {
        if (userId < 1 || userType == null || userType.isBlank() || account == null || account.isBlank()) {
            throw new IllegalArgumentException("A login user requires an id, user type and account");
        }
        roleCodes = Set.copyOf(roleCodes == null ? Set.of() : roleCodes);
        permissions = Set.copyOf(permissions == null ? Set.of() : permissions);
    }
}
