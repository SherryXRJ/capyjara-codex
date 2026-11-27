package com.capyjara.authorizationserver.authentication;

import java.util.Collection;
import java.util.List;

import com.capyjara.authorizationserver.oauth2.AuthorizationServerUserPrincipal;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Authenticated Web user identity shared by Spring Security and OIDC token customization. */
public final class WebUserPrincipal implements UserDetails, AuthorizationServerUserPrincipal, CredentialsContainer {

    private final int userId;
    private final String username;
    private String passwordHash;
    private final String displayName;
    private final String email;
    private final boolean enabled;

    public WebUserPrincipal(
            int userId, String username, String passwordHash, String displayName, String email, boolean enabled) {
        this.userId = userId;
        this.username = username;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
        this.email = email;
        this.enabled = enabled;
    }

    @Override
    public int userId() {
        return userId;
    }

    @Override
    public UserType userType() {
        return UserType.WEB;
    }

    @Override
    public String displayName() {
        return displayName;
    }

    @Override
    public String email() {
        return email;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public void eraseCredentials() {
        passwordHash = null;
    }
}
