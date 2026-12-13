package com.meridian.modules.auth.service;

import com.meridian.modules.auth.dto.RefreshResponse;
import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.modules.auth.service.AuthorizationSnapshotFactory.AuthorizationSnapshot;
import com.meridian.modules.auth.service.RefreshTokenService.RotatedRefreshToken;
import com.meridian.modules.system.shared.model.UserSummary;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.user.AuthUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;

@Service
public class RefreshFlowService {
    static final String REFRESH_HEADER = "X-Meridian-Refresh";
    static final String REFRESH_CONFIRMATION = "1";

    private final RefreshTokenService refreshTokenService;
    private final JwtTokenService jwtTokenService;
    private final AuthorizationSnapshotFactory authorizationSnapshotFactory;
    private final AuthCookieWriter authCookieWriter;
    private final TransactionTemplate transactionTemplate;

    public RefreshFlowService(
            RefreshTokenService refreshTokenService,
            JwtTokenService jwtTokenService,
            AuthorizationSnapshotFactory authorizationSnapshotFactory,
            AuthCookieWriter authCookieWriter,
            TransactionTemplate transactionTemplate
    ) {
        this.refreshTokenService = refreshTokenService;
        this.jwtTokenService = jwtTokenService;
        this.authorizationSnapshotFactory = authorizationSnapshotFactory;
        this.authCookieWriter = authCookieWriter;
        this.transactionTemplate = transactionTemplate;
    }

    public RefreshResponse refresh(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        requireRefreshConfirmation(httpRequest);
        String oldToken = authCookieWriter.readRefreshToken(httpRequest)
                .orElseThrow(this::invalidRefreshToken);
        TransactionResult<RefreshResponse, RotatedRefreshToken> rotated = transactionTemplate.execute(status -> {
            RotatedRefreshToken token = refreshTokenService.rotate(
                    oldToken, httpRequest.getRemoteAddr(), userAgent(httpRequest)
            );
            AuthUser user = token.user();
            if (!user.enabled()) {
                throw userDisabled();
            }
            AuthorizationSnapshot authorization = authorizationSnapshotFactory.create(user.id());
            JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(
                    user.id(), user.username(), authorization.authorities()
            );
            RefreshResponse response = new RefreshResponse(
                    accessToken.value(),
                    jwtTokenService.accessTtlSeconds(),
                    userSummary(user, authorization.roleCodes())
            );
            return new TransactionResult<>(response, token);
        });
        if (rotated == null) {
            throw invalidRefreshToken();
        }

        authCookieWriter.writeRefreshToken(rotated.sidecar().value(), httpResponse);
        return rotated.value();
    }

    private void requireRefreshConfirmation(HttpServletRequest request) {
        if (!REFRESH_CONFIRMATION.equals(request.getHeader(REFRESH_HEADER))) {
            throw new BusinessException(
                    AuthErrorCode.REFRESH_CONFIRMATION_REQUIRED,
                    "Refresh confirmation is required",
                    403
            );
        }
    }

    private UserSummary userSummary(AuthUser user, Set<String> roleCodes) {
        return new UserSummary(
                String.valueOf(user.id()),
                user.username(),
                user.nickname(),
                roleCodes
        );
    }

    private String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    private BusinessException userDisabled() {
        return new BusinessException(AuthErrorCode.USER_DISABLED, "User is disabled", 403);
    }

    private BusinessException invalidRefreshToken() {
        return new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "Invalid refresh token", 401);
    }

    private record TransactionResult<T, S>(T value, S sidecar) {
    }
}
