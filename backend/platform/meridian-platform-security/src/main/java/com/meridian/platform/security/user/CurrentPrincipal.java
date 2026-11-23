package com.meridian.platform.security.user;

import java.security.Principal;

public record CurrentPrincipal(Long userId, String username) implements Principal {
    @Override
    public String getName() {
        return username;
    }
}
