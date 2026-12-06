package com.meridian.platform.security.user;

import java.util.Optional;

public interface AuthUserLoader {
    Optional<AuthUser> findByUsername(String username);

    Optional<AuthUser> findByUsernameForLogin(String username);
    Optional<AuthUser> findActiveById(Long userId);
}
