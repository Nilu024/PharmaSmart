package com.pharmasmart.security;

import java.util.Collection;
import java.util.Set;
import java.util.stream.Collectors;

import com.pharmasmart.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Authenticated principal; carries id and display name so services need not re-query. */
public class AppUserDetails implements UserDetails {
    private final Long id;
    private final String fullName;
    private final String email;
    private final String password;
    private final boolean active;
    private final Set<String> roleNames;

    public AppUserDetails(User u) {
        this.id = u.getId();
        this.fullName = u.getFullName();
        this.email = u.getEmail();
        this.password = u.getPassword();
        this.active = u.isActive();
        this.roleNames = u.getRoles().stream().map(r -> r.getRoleName()).collect(Collectors.toUnmodifiableSet());
    }

    public Long getId() { return id; }
    public String getFullName() { return fullName; }
    public Set<String> getRoleNames() { return roleNames; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return roleNames.stream().map(r -> new SimpleGrantedAuthority("ROLE_" + r)).collect(Collectors.toList());
    }
    @Override public String getPassword() { return password; }
    @Override public String getUsername() { return email; }
    @Override public boolean isEnabled() { return active; }
}
