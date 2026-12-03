package com.capyjara.authorizationserver.authentication;

import com.capyjara.common.core.enums.UserTypeEnum;

import java.util.Collection;
import java.util.List;

import com.capyjara.authorizationserver.oauth2.AuthorizationServerUserPrincipal;
import com.capyjara.common.security.LoginUser;
import com.capyjara.common.security.LoginUserPrincipal;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.annotation.JsonProperty;

/** Authenticated Web user identity shared by Spring Security and OIDC token customization. */
public final class WebUserPrincipal implements UserDetails, AuthorizationServerUserPrincipal, CredentialsContainer,
        LoginUserPrincipal {

    private final int userId;
    private final String username;
    private String passwordHash;
    private final String displayName;
    private final String email;
    private final boolean enabled;

    @JsonCreator
    public WebUserPrincipal(
            @JsonProperty("userId") int userId,
            @JsonProperty("username") String username,
            @JsonProperty("displayName") String displayName,
            @JsonProperty("email") String email,
            @JsonProperty("enabled") boolean enabled,
            @JsonProperty("userType") UserTypeEnum userType) {
        this(userId, username, null, displayName, email, enabled);
        if (userType != UserTypeEnum.WEB) {
            throw new IllegalArgumentException("Unsupported user type for a web user principal");
        }
    }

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
    @JsonProperty("userId")
    public int userId() {
        return userId;
    }

    @Override
    @JsonProperty("userType")
    public UserTypeEnum userType() {
        return UserTypeEnum.WEB;
    }

    @Override
    public LoginUser toLoginUser() {
        return new LoginUser(userId, userType().name(), username, displayName, email, java.util.Set.of(), java.util.Set.of());
    }

    @Override
    @JsonProperty("displayName")
    public String displayName() {
        return displayName;
    }

    @Override
    @JsonProperty("email")
    public String email() {
        return email;
    }

    @Override
    public String getUsername() {
        return username;
    }

    @Override
    @JsonIgnore
    public String getPassword() {
        return passwordHash;
    }

    @Override
    @JsonIgnore
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of();
    }

    @Override
    @JsonIgnore
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    @JsonIgnore
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    @JsonIgnore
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
