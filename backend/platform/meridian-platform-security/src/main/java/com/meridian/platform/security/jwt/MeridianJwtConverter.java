package com.meridian.platform.security.jwt;

import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Creates the Meridian principal and authority snapshot from a decoded access-token JWT. */
public class MeridianJwtConverter implements Converter<Jwt, MeridianAuthenticationToken> {
    @Override
    public MeridianAuthenticationToken convert(Jwt jwt) {
        long userId;
        String username = jwt.getClaimAsString("username");
        try {
            userId = Long.parseLong(jwt.getSubject());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException("JWT subject must be a user id", exception);
        }
        if (username == null || username.isBlank()) {
            throw new IllegalArgumentException("JWT username claim is required");
        }

        MeridianAuthenticationToken token = new MeridianAuthenticationToken(
                new CurrentPrincipal(userId, username),
                authorities(jwt)
        );
        token.setDetails(jwt);
        return token;
    }

    private Collection<? extends GrantedAuthority> authorities(Jwt jwt) {
        Object claim = jwt.getClaim("authorities");
        if (!(claim instanceof Collection<?> values)) {
            throw new IllegalArgumentException("JWT authorities claim is required");
        }
        List<GrantedAuthority> authorities = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof String authority) || authority.isBlank()) {
                throw new IllegalArgumentException("JWT authorities claim must contain strings");
            }
            authorities.add(new SimpleGrantedAuthority(authority));
        }
        return List.copyOf(authorities);
    }
}
