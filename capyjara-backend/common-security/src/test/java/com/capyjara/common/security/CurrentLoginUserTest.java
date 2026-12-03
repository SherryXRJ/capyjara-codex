package com.capyjara.common.security;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.core.MethodParameter;
import static org.assertj.core.api.Assertions.*;

class CurrentLoginUserTest {
    private final CurrentLoginUserProvider provider = new CurrentLoginUserProvider();
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void bothEntrancesResolveSameImmutableUser() throws Exception {
        var user = new LoginUser(1, "WEB", "admin", "Admin", null, Set.of(), Set.of("sys:dictionary:read"));
        LoginUserPrincipal principal = () -> user;
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(principal, null, List.of()));
        var resolver = new CurrentLoginUserArgumentResolver(provider);
        var parameter = new MethodParameter(getClass().getDeclaredMethod("endpoint", LoginUser.class), 0);
        assertThat(resolver.supportsParameter(parameter)).isTrue();
        assertThat(SecurityUtils.requireLoginUser()).isEqualTo(provider.require());
        assertThat(SecurityUtils.findLoginUser()).contains(user);
        assertThat(SecurityUtils.requireWebLoginUser()).isEqualTo(user);
        var client = new LoginUser(1, "CLIENT", "customer", null, null, Set.of(), Set.of());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(client, null, List.of()));
        assertThatThrownBy(SecurityUtils::requireWebLoginUser)
                .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        assertThat(resolver.resolveArgument(parameter, null, null, null)).isEqualTo(provider.require());
        assertThatThrownBy(() -> user.permissions().add("bad")).isInstanceOf(UnsupportedOperationException.class);
    }
    void endpoint(@CurrentLoginUser LoginUser user) {}

    @Test void absentAnonymousAndUnsupportedAreDistinguished() {
        assertThat(provider.find()).isEmpty();
        assertThatThrownBy(provider::require).isInstanceOf(
                org.springframework.security.authentication.AuthenticationCredentialsNotFoundException.class);
        SecurityContextHolder.getContext().setAuthentication(new org.springframework.security.authentication.AnonymousAuthenticationToken(
                "test", "anonymous", List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        assertThat(provider.find()).isEmpty();
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated("unsupported", null, List.of()));
        assertThatThrownBy(provider::find).isInstanceOf(IllegalStateException.class);
    }
}
