package com.capyjara.authorizationserver.authentication;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.FactorGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class WebUserAuthenticationProvider implements AuthenticationProvider {

    private final UserDetailsService userDetailsService;
    private final PasswordEncoder passwordEncoder;
    private final RedisLoginAttemptService loginAttemptService;
    private final int failureThreshold;
    private final Duration lockDuration;

    public WebUserAuthenticationProvider(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder,
            RedisLoginAttemptService loginAttemptService,
            @Value("${authorization-server.login.failure-threshold:5}") int failureThreshold,
            @Value("${authorization-server.login.lock-duration:PT30M}") Duration lockDuration) {
        if (failureThreshold < 1) {
            throw new IllegalArgumentException("Login failure threshold must be greater than zero");
        }
        if (lockDuration.isNegative() || lockDuration.isZero() || lockDuration.toSeconds() < 1) {
            throw new IllegalArgumentException("Login lock duration must be at least one second");
        }
        this.userDetailsService = userDetailsService;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
        this.failureThreshold = failureThreshold;
        this.lockDuration = lockDuration;
    }

    @Override
    public Authentication authenticate(Authentication authentication) {
        String account = authentication.getName();
        if (loginAttemptService.isLocked(account)) {
            throw new LockedException(AuthenticationApiErrorCodeEnum.ACCOUNT_LOCKED.message());
        }

        UserDetails user;
        try {
            user = userDetailsService.loadUserByUsername(account);
        } catch (UsernameNotFoundException exception) {
            loginAttemptService.recordFailure(account, failureThreshold, lockDuration);
            throw new BadCredentialsException(AuthenticationApiErrorCodeEnum.INVALID_CREDENTIALS.message());
        }
        if (!passwordEncoder.matches(String.valueOf(authentication.getCredentials()), user.getPassword())) {
            loginAttemptService.recordFailure(account, failureThreshold, lockDuration);
            throw new BadCredentialsException(AuthenticationApiErrorCodeEnum.INVALID_CREDENTIALS.message());
        }

        if (!user.isEnabled()) {
            throw new DisabledException(AuthenticationApiErrorCodeEnum.ACCOUNT_DISABLED.message());
        }
        loginAttemptService.clear(account);
        return UsernamePasswordAuthenticationToken.authenticated(
                user,
                null,
                java.util.List.of(FactorGrantedAuthority.withAuthority(
                                FactorGrantedAuthority.PASSWORD_AUTHORITY)
                        .issuedAt(Instant.now())
                        .build()));
    }

    @Override
    public boolean supports(Class<?> authentication) {
        return UsernamePasswordAuthenticationToken.class.isAssignableFrom(authentication);
    }
}
