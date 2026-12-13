package com.meridian.modules.auth.service;

import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.config.RefreshCookieProperties;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Optional;

@Service
public class AuthCookieWriter {
    private final RefreshCookieService refreshCookieService;
    private final JwtProperties jwtProperties;
    private final RefreshCookieProperties cookieProperties;

    public AuthCookieWriter(
            RefreshCookieService refreshCookieService,
            JwtProperties jwtProperties,
            RefreshCookieProperties cookieProperties
    ) {
        this.refreshCookieService = refreshCookieService;
        this.jwtProperties = jwtProperties;
        this.cookieProperties = cookieProperties;
    }

    public Optional<String> readRefreshToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return Optional.empty();
        }
        return Arrays.stream(cookies)
                .filter(cookie -> cookieProperties.name().equals(cookie.getName()))
                .map(Cookie::getValue)
                .filter(value -> !value.isBlank())
                .findFirst();
    }

    public void writeRefreshToken(String refreshToken, HttpServletResponse response) {
        ResponseCookie cookie = refreshCookieService.create(
                refreshToken, jwtProperties.refreshTokenTtlSeconds()
        );
        response.addHeader("Set-Cookie", cookie.toString());
    }

    public void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = refreshCookieService.clear();
        response.addHeader("Set-Cookie", cookie.toString());
    }
}
