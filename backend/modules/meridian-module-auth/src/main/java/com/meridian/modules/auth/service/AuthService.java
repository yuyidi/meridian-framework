package com.meridian.modules.auth.service;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.dto.RefreshResponse;
import com.meridian.modules.auth.entity.LoginLogEntity;
import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.modules.auth.mapper.LoginLogMapper;
import com.meridian.modules.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.meridian.modules.auth.service.RefreshTokenService.RotatedRefreshToken;
import com.meridian.modules.system.model.UserSummary;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.config.RefreshCookieProperties;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.permission.PermissionProvider;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Optional;

@Service
public class AuthService {
    public static final String REFRESH_HEADER = "X-Meridian-Refresh";
    public static final String REFRESH_CONFIRMATION = "1";

    private final AuthUserLoader userLoader;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final PermissionProvider permissionProvider;
    private final RefreshTokenService refreshTokenService;
    private final RefreshCookieService refreshCookieService;
    private final LoginLogMapper loginLogMapper;
    private final RefreshCookieProperties cookieProperties;
    private final JwtProperties jwtProperties;
    private final TransactionTemplate transactionTemplate;
    private final Clock clock;

    public AuthService(
            AuthUserLoader userLoader,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            PermissionProvider permissionProvider,
            RefreshTokenService refreshTokenService,
            RefreshCookieService refreshCookieService,
            LoginLogMapper loginLogMapper,
            RefreshCookieProperties cookieProperties,
            JwtProperties jwtProperties,
            TransactionTemplate transactionTemplate,
            Clock clock
    ) {
        this.userLoader = userLoader;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.permissionProvider = permissionProvider;
        this.refreshTokenService = refreshTokenService;
        this.refreshCookieService = refreshCookieService;
        this.loginLogMapper = loginLogMapper;
        this.cookieProperties = cookieProperties;
        this.jwtProperties = jwtProperties;
        this.transactionTemplate = transactionTemplate;
        this.clock = clock;
    }

    public LoginResponse login(
            LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthUser user = userLoader.findByUsername(request.username())
                .orElseThrow(() -> invalidCredentials());
        if (!passwordEncoder.matches(request.password(), user.passwordHash())) {
            throw invalidCredentials();
        }
        if (!user.enabled()) {
            throw userDisabled();
        }

        JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(user.id(), user.username());
        TransactionResult<LoginResponse, IssuedRefreshToken> persisted = transactionTemplate.execute(status -> {
            IssuedRefreshToken refreshToken = refreshTokenService.issue(
                    user.id(), httpRequest.getRemoteAddr(), userAgent(httpRequest)
            );
            writeSuccessLog(request.username(), user.id(), httpRequest);
            LoginResponse response = new LoginResponse(
                    accessToken.value(),
                    jwtTokenService.accessTtlSeconds(),
                    userSummary(user)
            );
            return new TransactionResult<>(response, refreshToken);
        });
        if (persisted == null) {
            throw invalidCredentials();
        }

        setCookie(httpResponse, refreshCookieService.create(
                persisted.sidecar().value(), refreshMaxAge()
        ));
        return persisted.value();
    }

    public RefreshResponse refresh(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        requireRefreshConfirmation(httpRequest);
        String oldToken = readRefreshToken(httpRequest).orElseThrow(this::invalidRefreshToken);
        TransactionResult<RefreshResponse, RotatedRefreshToken> rotated = transactionTemplate.execute(status -> {
            RotatedRefreshToken token = refreshTokenService.rotate(
                    oldToken, httpRequest.getRemoteAddr(), userAgent(httpRequest)
            );
            AuthUser user = token.user();
            if (!user.enabled()) {
                throw userDisabled();
            }
            JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(user.id(), user.username());
            RefreshResponse response = new RefreshResponse(
                    accessToken.value(),
                    jwtTokenService.accessTtlSeconds(),
                    userSummary(user)
            );
            return new TransactionResult<>(response, token);
        });
        if (rotated == null) {
            throw invalidRefreshToken();
        }

        setCookie(httpResponse, refreshCookieService.create(
                rotated.sidecar().value(), refreshMaxAge()
        ));
        return rotated.value();
    }

    public void logout(HttpServletRequest httpRequest, HttpServletResponse httpResponse) {
        requireRefreshConfirmation(httpRequest);
        readRefreshToken(httpRequest).ifPresent(refreshTokenService::revoke);
        setCookie(httpResponse, refreshCookieService.clear());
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

    private Optional<String> readRefreshToken(HttpServletRequest request) {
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

    private void setCookie(HttpServletResponse response, ResponseCookie cookie) {
        response.addHeader("Set-Cookie", cookie.toString());
    }

    private void writeSuccessLog(String username, Long userId, HttpServletRequest request) {
        LoginLogEntity log = new LoginLogEntity();
        log.setUsername(username);
        log.setUserId(userId);
        log.setLoginResult("SUCCESS");
        log.setFailureReason(null);
        log.setIp(request.getRemoteAddr());
        log.setUserAgent(userAgent(request));
        log.setLoginAt(LocalDateTime.now(clock));
        loginLogMapper.insert(log);
    }

    private UserSummary userSummary(AuthUser user) {
        return new UserSummary(
                String.valueOf(user.id()),
                user.username(),
                user.nickname(),
                permissionProvider.loadRoleCodes(user.id())
        );
    }

    private String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    private java.time.Duration refreshMaxAge() {
        return jwtProperties.refreshTokenTtlSeconds();
    }

    private record TransactionResult<T, S>(T value, S sidecar) {}

    private BusinessException invalidCredentials() {
        return new BusinessException(AuthErrorCode.INVALID_CREDENTIALS, "Invalid username or password", 400);
    }

    private BusinessException userDisabled() {
        return new BusinessException(AuthErrorCode.USER_DISABLED, "User is disabled", 403);
    }

    private BusinessException invalidRefreshToken() {
        return new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID, "Invalid refresh token", 401);
    }
}
