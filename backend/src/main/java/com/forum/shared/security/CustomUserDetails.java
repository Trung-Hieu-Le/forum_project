package com.forum.shared.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.User;

import java.util.Collection;

public class CustomUserDetails extends User {
    private final Long id;
    private final String role;
    private final boolean accountEnabled;

    public CustomUserDetails(String username, String password, Collection<? extends GrantedAuthority> authorities, Long id, String role) {
        this(username, password, authorities, id, role, true);
    }

    /** {@code accountEnabled} false = a disabled (read-only) account; it can still authenticate. */
    public CustomUserDetails(String username, String password, Collection<? extends GrantedAuthority> authorities, Long id, String role,
                             boolean accountEnabled) {
        super(username, password, authorities);
        this.id = id;
        this.role = role;
        this.accountEnabled = accountEnabled;
    }

    public boolean isAccountEnabled() {
        return accountEnabled;
    }

    public Long getId() {
        return id;
    }

    public String getRole() {
        return role;
    }
}
