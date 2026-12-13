package com.meridian.modules.auth.service;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.error.AuthErrorCode;
import com.meridian.modules.auth.service.AuthorizationSnapshotFactory.AuthorizationSnapshot;
import com.meridian.modules.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.meridian.modules.system.shared.model.UserSummary;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.Set;

@Service
public class LoginService {
    private final AuthUserLoader userLoader;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final AuthorizationSnapshotFactory authorizationSnapshotFactory;
    private final RefreshTokenService refreshTokenService;
    private final AuthCookieWriter authCookieWriter;
    private final LoginLogWriter loginLogWriter;
    private final TransactionTemplate transactionTemplate;
    private final LoginFailureThrottleService loginFailureThrottleService;
    private final ClientIpResolver clientIpResolver;

    public LoginService(
            AuthUserLoader userLoader,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            AuthorizationSnapshotFactory authorizationSnapshotFactory,
            RefreshTokenService refreshTokenService,
            AuthCookieWriter authCookieWriter,
            LoginLogWriter loginLogWriter,
            TransactionTemplate transactionTemplate,
            LoginFailureThrottleService loginFailureThrottleService,
            ClientIpResolver clientIpResolver
    ) {
        this.userLoader = userLoader;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.authorizationSnapshotFactory = authorizationSnapshotFactory;
        this.refreshTokenService = refreshTokenService;
        this.authCookieWriter = authCookieWriter;
        this.loginLogWriter = loginLogWriter;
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

                AuthorizationSnapshot authorization = authorizationSnapshotFactory.create(user.id());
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

            authCookieWriter.writeRefreshToken(persisted.sidecar().value(), httpResponse);
            writeSuccessLog(request.username(), Long.parseLong(persisted.value().user().id()), httpRequest);
            return persisted.value();
        } finally {
            if (!loginSucceeded) {
                loginFailureThrottleService.recordFailure(request.username(), clientIp);
            }
        }
    }

    private void writeSuccessLog(String username, Long userId, HttpServletRequest request) {
        loginLogWriter.recordSuccess(username, userId, clientIpResolver.resolve(request), userAgent(request));
    }

    private void writeFailureLog(String username, String reason, HttpServletRequest request) {
        loginLogWriter.recordFailure(username, reason, clientIpResolver.resolve(request), userAgent(request));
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

    private record TransactionResult<T, S>(T value, S sidecar) {
    }
}
