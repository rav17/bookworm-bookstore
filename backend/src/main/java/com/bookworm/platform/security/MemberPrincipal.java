package com.bookworm.platform.security;

import java.util.Collection;
import java.util.UUID;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

public final class MemberPrincipal implements UserDetails {

    private static final long serialVersionUID = 1L;

    private final UUID memberId;
    private final UserDetails credentials;

    public MemberPrincipal(UUID memberId, UserDetails credentials) {
        this.memberId = memberId;
        this.credentials = credentials;
    }

    public UUID memberId() {
        return memberId;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return credentials.getAuthorities();
    }

    @Override
    public String getPassword() {
        return credentials.getPassword();
    }

    @Override
    public String getUsername() {
        return credentials.getUsername();
    }

    @Override
    public boolean isAccountNonExpired() {
        return credentials.isAccountNonExpired();
    }

    @Override
    public boolean isAccountNonLocked() {
        return credentials.isAccountNonLocked();
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return credentials.isCredentialsNonExpired();
    }

    @Override
    public boolean isEnabled() {
        return credentials.isEnabled();
    }
}
