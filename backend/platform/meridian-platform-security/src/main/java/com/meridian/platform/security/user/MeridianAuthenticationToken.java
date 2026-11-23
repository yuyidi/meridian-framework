package com.meridian.platform.security.user;

import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;

public class MeridianAuthenticationToken extends AbstractAuthenticationToken {
    private final CurrentPrincipal principal;

    public MeridianAuthenticationToken(
            CurrentPrincipal principal,
            Collection<? extends GrantedAuthority> authorities
    ) {
        super(authorities);
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return null;
    }

    @Override
    public CurrentPrincipal getPrincipal() {
        return principal;
    }
}
