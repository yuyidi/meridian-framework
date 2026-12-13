package com.meridian.modules.auth.service;

import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.platform.core.exception.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;

@Service
public class LogoutService {
    private final RefreshTokenService refreshTokenService;
    private final AuthCookieWriter authCookieWriter;

    public LogoutService(RefreshTokenService refreshTokenService, AuthCookieWriter authCookieWriter) {
        this.refreshTokenService = refreshTokenService;
        this.authCookieWriter = authCookieWriter;
    }

    public void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        requireRefreshConfirmation(httpRequest);
        authCookieWriter.readRefreshToken(httpRequest).ifPresent(refreshTokenService::revoke);
        authCookieWriter.clearRefreshCookie(httpResponse);
    }

    private void requireRefreshConfirmation(HttpServletRequest request) {
        if (!AuthConfirmationPolicy.REFRESH_CONFIRMATION.equals(
                request.getHeader(AuthConfirmationPolicy.REFRESH_HEADER))) {
            throw new BusinessException(
                    AuthErrorCode.REFRESH_CONFIRMATION_REQUIRED,
                    "Refresh confirmation is required",
                    403
            );
        }
    }
}
