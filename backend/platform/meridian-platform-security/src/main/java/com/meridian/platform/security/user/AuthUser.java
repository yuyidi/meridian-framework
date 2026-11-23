package com.meridian.platform.security.user;

public record AuthUser(
        Long id,
        String username,
        String passwordHash,
        String nickname,
        boolean enabled
) {}
