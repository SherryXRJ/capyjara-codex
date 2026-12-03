package com.capyjara.common.security;

import java.util.Optional;

/** Injectable facade over the shared current-thread identity resolver. */
public class CurrentLoginUserProvider {
    public Optional<LoginUser> find() {
        return SecurityUtils.findLoginUser();
    }

    public LoginUser require() {
        return SecurityUtils.requireLoginUser();
    }
}
