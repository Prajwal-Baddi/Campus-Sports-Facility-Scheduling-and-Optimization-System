package com.campus.scheduling.engine.wt.security;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.campus.scheduling.common.enums.Role;
import com.campus.scheduling.engine.dbms.entity.User;

/**
 * Authenticated principal (E1). Built from the stored user record, never from client-supplied data.
 */
public class AuthenticatedUser implements UserDetails, CredentialsContainer {

    private static final long serialVersionUID = 1L;

    private final Long id;
    private final String email;
    private final Role role;
    private final boolean active;
    private String passwordHash;

    private AuthenticatedUser(Long id, String email, Role role, boolean active, String passwordHash) {
        this.id = id;
        this.email = email;
        this.role = role;
        this.active = active;
        this.passwordHash = passwordHash;
    }

    /** Principal for the login check; carries the password hash until authentication completes. */
    public static AuthenticatedUser forLogin(User user) {
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole(), user.isActive(),
                user.getPasswordHash());
    }

    /** Principal for token-authenticated requests; carries no credentials. */
    public static AuthenticatedUser forRequest(User user) {
        return new AuthenticatedUser(user.getId(), user.getEmail(), user.getRole(), user.isActive(), null);
    }

    public Long id() {
        return id;
    }

    public Role role() {
        return role;
    }

    public String email() {
        return email;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority(role.authority()));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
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
        return active;
    }

    @Override
    public void eraseCredentials() {
        this.passwordHash = null;
    }

    @Override
    public boolean equals(Object o) {
        return this == o || (o instanceof AuthenticatedUser other && Objects.equals(id, other.id));
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(id);
    }

    @Override
    public String toString() {
        return "AuthenticatedUser[id=" + id + ", role=" + role + "]";
    }
}