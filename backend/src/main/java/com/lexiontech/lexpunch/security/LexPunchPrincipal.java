package com.lexiontech.lexpunch.security;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class LexPunchPrincipal implements UserDetails {

    private final UUID userId;
    private final UUID companyId;
    private final UUID employeeId;
    private final String email;
    private final boolean platformAdmin;
    private final Set<String> roles;
    private final Set<String> permissions;
    private final Collection<GrantedAuthority> authorities;

    public LexPunchPrincipal(
        UUID userId,
        UUID companyId,
        UUID employeeId,
        String email,
        boolean platformAdmin,
        Set<String> roles,
        Set<String> permissions
    ) {
        this.userId = userId;
        this.companyId = companyId;
        this.employeeId = employeeId;
        this.email = email;
        this.platformAdmin = platformAdmin;
        this.roles = Set.copyOf(roles);
        this.permissions = Set.copyOf(permissions);

        Set<GrantedAuthority> auths = new HashSet<>();
        for (String role : roles) {
            auths.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        for (String perm : permissions) {
            auths.add(new SimpleGrantedAuthority("PERM_" + perm));
        }
        this.authorities = Set.copyOf(auths);
    }

    public UUID getUserId() { return userId; }
    public UUID getCompanyId() { return companyId; }
    public UUID getEmployeeId() { return employeeId; }
    public String getEmail() { return email; }
    public boolean isPlatformAdmin() { return platformAdmin; }
    public Set<String> getRoles() { return roles; }
    public Set<String> getPermissions() { return permissions; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() { return authorities; }
    @Override public String getPassword() { return ""; }
    @Override public String getUsername() { return email; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isAccountNonLocked() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
    @Override public boolean isEnabled() { return true; }
}
