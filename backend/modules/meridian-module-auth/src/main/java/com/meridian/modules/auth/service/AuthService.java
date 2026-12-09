package com.meridian.modules.auth.service;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.dto.RefreshResponse;
import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.modules.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.meridian.modules.auth.service.RefreshTokenService.RotatedRefreshToken;
import com.meridian.modules.system.shared.model.UserSummary;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.config.RefreshCookieProperties;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.permission.PermissionCodeValidator;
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

import java.util.Arrays;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class AuthService {
    public static final String REFRESH_HEADER = "X-Meridian-Refresh";
    public static final String REFRESH_CONFIRMATION = "1";
    private static final Pattern ROLE_CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]{1,63}$");

    private final AuthUserLoader userLoader;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final PermissionProvider permissionProvider;
    private final RefreshTokenService refreshTokenService;
    private final RefreshCookieService refreshCookieService;
    private final LoginLogWriter loginLogWriter;
    private final RefreshCookieProperties cookieProperties;
    private final JwtProperties jwtProperties;
    private final TransactionTemplate transactionTemplate;
    private final LoginFailureThrottleService loginFailureThrottleService;
    private final ClientIpResolver clientIpResolver;

    public AuthService(
            AuthUserLoader userLoader,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            PermissionProvider permissionProvider,
            RefreshTokenService refreshTokenService,
            RefreshCookieService refreshCookieService,
            LoginLogWriter loginLogWriter,
            RefreshCookieProperties cookieProperties,
            JwtProperties jwtProperties,
            TransactionTemplate transactionTemplate,
            LoginFailureThrottleService loginFailureThrottleService,
            ClientIpResolver clientIpResolver
    ) {
        this.userLoader = userLoader;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.permissionProvider = permissionProvider;
        this.refreshTokenService = refreshTokenService;
        this.refreshCookieService = refreshCookieService;
        this.loginLogWriter = loginLogWriter;
        this.cookieProperties = cookieProperties;
        this.jwtProperties = jwtProperties;
        this.transactionTemplate = transactionTemplate;
        this.loginFailureThrottleService = loginFailureThrottleService;
        this.clientIpResolver = clientIpResolver;
    }

    public LoginResponse login(
            LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        String clientIp = clientIpResolver.resolve(httpRequest);
        if (!loginFailureThrottleService.tryAcquireFailureAdmission(request.username(), clientIp)) {
            throw tooManyLoginAttempts();
        }
        boolean loginSucceeded = false;
        try {
            TransactionResult<LoginResponse, IssuedRefreshToken> persisted = transactionTemplate.execute(status -> {
                AuthUser user = userLoader.findByUsernameForLogin(request.username()).orElse(null);
                if (user == null) {
                    writeFailureLog(request.username(), "INVALID_CREDENTIALS", httpRequest);
                    throw invalidCredentials();
                }
                if (!passwordEncoder.matches(request.password(), user.passwordHash())) {
                    writeFailureLog(request.username(), "INVALID_CREDENTIALS", httpRequest);
                    throw invalidCredentials();
                }
                if (!user.enabled()) {
                    writeFailureLog(request.username(), "USER_DISABLED", httpRequest);
                    throw userDisabled();
                }

                AuthorizationSnapshot authorization = authorizationSnapshot(user.id());
                JwtTokenService.IssuedToken accessToken = jwtTokenService.issueAccessToken(
                        user.id(), user.username(), authorization.authorities()
                );
                IssuedRefreshToken refreshToken = refreshTokenService.issue(
                        user.id(), clientIp, userAgent(httpRequest)
                );
                LoginResponse response = new LoginResponse(
                        accessToken.value(),
                        jwtTokenService.accessTtlSeconds(),
                        userSummary(user, authorization.roleCodes())
                );
                return new TransactionResult<>(response, refreshToken);
            });
            if (persisted == null) {
                throw invalidCredentials();
            }
            loginFailureThrottleService.recordSuccess(request.username(), clientIp);
            loginSucceeded = true;

            setCookie(httpResponse, refreshCookieService.create(
                    persisted.sidecar().value(), refreshMaxAge()
            ));
            writeSuccessLog(request.username(), Long.parseLong(persisted.value().user().id()), httpRequest);
            return persisted.value();
        } finally {
            if (!loginSucceeded) {
                loginFailureThrottleService.recordFailure(request.username(), clientIp);
            }
        }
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
            AuthorizationSnapshot authorization = authorizationSnapshot(user.id());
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
        loginLogWriter.recordSuccess(username, userId, clientIpResolver.resolve(request), userAgent(request));
    }

    private void writeFailureLog(String username, String reason, HttpServletRequest request) {
        loginLogWriter.recordFailure(username, reason, clientIpResolver.resolve(request), userAgent(request));
    }

    private AuthorizationSnapshot authorizationSnapshot(Long userId) {
        Set<String> roleCodes = Optional.ofNullable(permissionProvider.loadRoleCodes(userId))
                .orElseGet(Set::of);
        Set<String> permissions = Optional.ofNullable(permissionProvider.loadPermissions(userId))
                .orElseGet(Set::of);
        return new AuthorizationSnapshot(roleCodes, authorityNames(roleCodes, permissions));
    }

    private UserSummary userSummary(AuthUser user, Set<String> roleCodes) {
        return new UserSummary(
                String.valueOf(user.id()),
                user.username(),
                user.nickname(),
                roleCodes
        );
    }

    private Collection<String> authorityNames(Set<String> roleCodes, Set<String> permissions) {
        Set<String> authorities = new LinkedHashSet<>();
        roleCodes.stream()
                .filter(this::isValidRoleCode)
                .map(roleCode -> "ROLE_" + roleCode)
                .forEach(authorities::add);
        permissions.stream()
                .filter(PermissionCodeValidator::isValid)
                .map(permission -> "PERMISSION_" + permission)
                .forEach(authorities::add);
        return List.copyOf(authorities);
    }

    private boolean isValidRoleCode(String roleCode) {
        return roleCode != null
                && !roleCode.startsWith("ROLE_")
                && ROLE_CODE_PATTERN.matcher(roleCode).matches();
    }

    private String userAgent(HttpServletRequest request) {
        return request.getHeader("User-Agent");
    }

    private java.time.Duration refreshMaxAge() {
        return jwtProperties.refreshTokenTtlSeconds();
    }

    private record TransactionResult<T, S>(T value, S sidecar) {}

    private record AuthorizationSnapshot(Set<String> roleCodes, Collection<String> authorities) {}

    private BusinessException tooManyLoginAttempts() {
        return new BusinessException(
                AuthErrorCode.LOGIN_THROTTLED,
                "Too many failed login attempts",
                429
        );
    }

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
