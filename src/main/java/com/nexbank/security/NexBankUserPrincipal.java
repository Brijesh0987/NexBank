
package com.nexbank.security;

import com.nexbank.entity.UserRole;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.List;
import java.util.Objects;

public class NexBankUserPrincipal implements UserDetails {

    private final Long userId;
    private final String email;
    private final String passwordHash;
    private final UserRole role;

    // Constructor with the persisted user role.
    public NexBankUserPrincipal(
            Long userId,
            String email,
            String passwordHash,
            UserRole role
    ) {
        this.userId = Objects.requireNonNull(userId, "User ID is required.");
        this.email = Objects.requireNonNull(email, "Email is required.");
        this.passwordHash = Objects.requireNonNull(
                passwordHash,
                "Password hash is required."
        );
        this.role = Objects.requireNonNull(role, "User role is required.");
    }

    // Backward-compatible constructor.
    // Existing code using three arguments will default to CUSTOMER.
    public NexBankUserPrincipal(
            Long userId,
            String email,
            String passwordHash
    ) {
        this(userId, email, passwordHash, UserRole.CUSTOMER);
    }

    public Long getUserId() {
        return userId;
    }

    public UserRole getRole() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {

        return List.of(
                new SimpleGrantedAuthority("ROLE_" + role.name())
        );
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
        return true;
    }
}
