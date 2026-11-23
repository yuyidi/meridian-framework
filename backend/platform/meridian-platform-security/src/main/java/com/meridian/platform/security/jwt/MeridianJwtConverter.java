package com.meridian.platform.security.jwt;

import com.meridian.platform.security.user.CurrentPrincipal;
import com.meridian.platform.security.user.MeridianAuthenticationToken;
import java.util.List;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** Creates the minimal Meridian principal from a decoded access-token JWT. */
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
                List.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        token.setDetails(jwt);
        return token;
    }
}
