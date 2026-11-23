package com.meridian.modules.auth.service;

import com.meridian.platform.security.config.RefreshCookieProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.time.Duration;

@Service
public class RefreshCookieService {
    private final RefreshCookieProperties properties;

    public RefreshCookieService(RefreshCookieProperties properties) {
        this.properties = properties;
    }

    public ResponseCookie create(String token, Duration maxAge) {
        return buildCookie(token, maxAge);
    }

    public ResponseCookie clear() {
        return buildCookie("", Duration.ZERO);
    }

    private ResponseCookie buildCookie(String token, Duration maxAge) {
        return ResponseCookie.from(properties.name(), token)
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite("Strict")
                .path(properties.path())
                .maxAge(maxAge)
                .build();
    }
}
