package com.meridian.modules.auth.service;

import com.meridian.modules.auth.dto.LoginRequest;
import com.meridian.modules.auth.dto.LoginResponse;
import com.meridian.modules.auth.entity.LoginLogEntity;
import com.meridian.modules.auth.mapper.LoginLogMapper;
import com.meridian.modules.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.meridian.modules.auth.service.RefreshTokenService.RotatedRefreshToken;
import com.meridian.platform.core.exception.BusinessException;
import com.meridian.platform.security.config.JwtProperties;
import com.meridian.platform.security.config.RefreshCookieProperties;
import com.meridian.platform.security.jwt.JwtTokenService;
import com.meridian.platform.security.permission.PermissionProvider;
import com.meridian.platform.security.user.AuthUser;
import com.meridian.platform.security.user.AuthUserLoader;
import jakarta.servlet.http.Cookie;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.slf4j.Logger;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthServiceTest {

    private static final String COOKIE_NAME = "meridian_refresh_token";

    private final AuthUserLoader userLoader = Mockito.mock(AuthUserLoader.class);
    private final PasswordEncoder passwordEncoder = Mockito.mock(PasswordEncoder.class);
    private final JwtTokenService jwtTokenService = Mockito.mock(JwtTokenService.class);
    private final PermissionProvider permissionProvider = Mockito.mock(PermissionProvider.class);
    private final RefreshTokenService refreshTokenService = Mockito.mock(RefreshTokenService.class);
    private final RefreshCookieService refreshCookieService = Mockito.mock(RefreshCookieService.class);
    private final LoginLogWriter loginLogWriter = Mockito.mock(LoginLogWriter.class);
    private final PlatformTransactionManager transactionManager = Mockito.mock(PlatformTransactionManager.class);

    private final RefreshCookieProperties cookieProperties = new RefreshCookieProperties(
            COOKIE_NAME, "/api/auth", false
    );

    private final JwtProperties jwtProperties = new JwtProperties(
            "test-secret-that-is-at-least-32-bytes-long",
            "meridian-test",
            Duration.ofHours(2),
            Duration.ofSeconds(604800)
    );
    private final TransactionTemplate transactionTemplate = new TransactionTemplate(transactionManager);

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(
                userLoader,
                passwordEncoder,
                jwtTokenService,
                permissionProvider,
                refreshTokenService,
                refreshCookieService,
                loginLogWriter,
                cookieProperties,
                jwtProperties,
                transactionTemplate
        );
    }

    @Test
    void loginSucceedsCommitsRefreshTokenThenSetsCookieAndRecordsSuccessLog() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsername("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(1L, "admin"))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));

        MockHttpServletRequest request = loginRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginResponse result = service.login(new LoginRequest("admin", "password"), request, response);

        assertThat(result.accessToken()).isEqualTo("access-token");
        assertThat(result.expiresIn()).isEqualTo(7200L);
        assertThat(result.user().id()).isEqualTo("1");
        assertThat(result.user().username()).isEqualTo("admin");
        assertThat(result.user().nickname()).isEqualTo("Administrator");
        assertThat(result.user().roles()).containsExactly("SUPER_ADMIN");
        assertThat(response.getHeader("Set-Cookie")).contains(COOKIE_NAME);
        verify(refreshCookieService).create("opaque-refresh-token", Duration.ofSeconds(604800));

        var loginOrder = inOrder(transactionManager, refreshCookieService, loginLogWriter);
        loginOrder.verify(transactionManager).commit(any());
        loginOrder.verify(refreshCookieService).create("opaque-refresh-token", Duration.ofSeconds(604800));
        loginOrder.verify(loginLogWriter).recordSuccess("admin", 1L, "192.0.2.10", "agent");
    }

    @Test
    void isolatedLoginLogDegradationCannotFailLoginOrUndoCommittedRefreshCookie() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsername("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(1L, "admin"))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));

        LoginLogMapper degradedMapper = Mockito.mock(LoginLogMapper.class);
        Logger degradedLogger = Mockito.mock(Logger.class);
        RuntimeException persistenceFailure = new RuntimeException("login log table unavailable");
        doThrow(persistenceFailure).when(degradedMapper).insert(any(LoginLogEntity.class));
        AuthService serviceWithDegradedAuditLog = new AuthService(
                userLoader,
                passwordEncoder,
                jwtTokenService,
                permissionProvider,
                refreshTokenService,
                refreshCookieService,
                new LoginLogWriter(
                        degradedMapper,
                        Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC),
                        degradedLogger
                ),
                cookieProperties,
                jwtProperties,
                transactionTemplate
        );

        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginResponse result = serviceWithDegradedAuditLog.login(
                new LoginRequest("admin", "password"), loginRequest(), response
        );

        assertThat(result.accessToken()).isEqualTo("access-token");
        assertThat(response.getHeader("Set-Cookie")).contains(COOKIE_NAME);
        verify(transactionManager).commit(any());
        verify(transactionManager, never()).rollback(any());
        verify(degradedLogger).error(
                eq("Login audit log persistence failed (loginResult={}, failureReason={})"),
                eq("SUCCESS"),
                isNull(),
                same(persistenceFailure)
        );
    }

    @Test
    void unknownUserAndPasswordMismatchBothThrowAuth1001() {
        when(userLoader.findByUsername("unknown")).thenReturn(Optional.empty());
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsername("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> service.login(
                new LoginRequest("unknown", "password"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1001"));
        assertThatThrownBy(() -> service.login(
                new LoginRequest("admin", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1001"));

        verify(loginLogWriter).recordFailure("unknown", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        verify(loginLogWriter).recordFailure("admin", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        verify(refreshTokenService, never()).issue(any(), any(), any());
        verify(refreshCookieService, never()).create(any(), any());
    }

    @Test
    void loginRejectsDisabledUserWithAuth1005() {
        when(userLoader.findByUsername("disabled")).thenReturn(Optional.of(new AuthUser(
                2L, "disabled", "encoded-password", "Disabled User", false
        )));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);

        assertThatThrownBy(() -> service.login(
                new LoginRequest("disabled", "password"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1005"));

        verify(loginLogWriter).recordFailure("disabled", "USER_DISABLED", "192.0.2.10", "agent");
        verify(refreshTokenService, never()).issue(any(), any(), any());
        verify(refreshCookieService, never()).create(any(), any());
    }

    @Test
    void refreshRotatesTokenIssuesAccessTokenAndSetsNewCookie() {
        Cookie cookie = new Cookie(COOKIE_NAME, "old-refresh-token");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Meridian-Refresh", "1");
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("User-Agent", "agent");
        request.setCookies(cookie);
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(refreshTokenService.rotate("old-refresh-token", "192.0.2.10", "agent"))
                .thenReturn(new RotatedRefreshToken(10L, 20L, 1L, "new-refresh-token", user));
        when(jwtTokenService.issueAccessToken(1L, "admin"))
                .thenReturn(new JwtTokenService.IssuedToken("new-access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(refreshCookieService.create("new-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("new-refresh-token", Duration.ofSeconds(604800)));

        MockHttpServletResponse response = new MockHttpServletResponse();
        var result = service.refresh(request, response);

        assertThat(result.accessToken()).isEqualTo("new-access-token");
        assertThat(result.expiresIn()).isEqualTo(7200L);
        assertThat(result.user().id()).isEqualTo("1");
        assertThat(response.getHeader("Set-Cookie")).contains(COOKIE_NAME);
        assertThat(result.user().username()).isEqualTo("admin");
        verify(userLoader, never()).findActiveById(any());
        verify(transactionManager).commit(any());
        verify(transactionManager, never()).rollback(any());
        var refreshOrder = inOrder(transactionManager, refreshCookieService);
        refreshOrder.verify(transactionManager).commit(any());
        refreshOrder.verify(refreshCookieService).create("new-refresh-token", Duration.ofSeconds(604800));
    }

    @Test
    void refreshTokenResponseFailureRollsBackRotationAndDoesNotExposeCookie() {
        RuntimeException responseFailure = new RuntimeException("access token failed");
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        MockHttpServletRequest request = refreshRequest("old-refresh-token");
        when(refreshTokenService.rotate("old-refresh-token", "192.0.2.10", "agent"))
                .thenReturn(new RotatedRefreshToken(10L, 20L, 1L, "new-refresh-token", user));
        when(jwtTokenService.issueAccessToken(1L, "admin")).thenThrow(responseFailure);

        assertThatThrownBy(() -> service.refresh(request, new MockHttpServletResponse()))
                .isSameAs(responseFailure);

        verify(userLoader, never()).findActiveById(any());
        verify(refreshCookieService, never()).create(any(), any());
        verify(transactionManager).rollback(any());
        verify(transactionManager, never()).commit(any());
    }

    @Test
    void refreshRejectsDisabledUserWithAuth1005() {
        MockHttpServletRequest request = refreshRequest("disabled-refresh-token");
        when(refreshTokenService.rotate("disabled-refresh-token", "192.0.2.10", "agent"))
                .thenReturn(new RotatedRefreshToken(
                        10L, 20L, 2L, "new-refresh-token",
                        new AuthUser(2L, "disabled", "encoded-password", "Disabled User", false)
                ));

        assertThatThrownBy(() -> service.refresh(request, new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1005"));
    }

    @Test
    void logoutRevokesCurrentRefreshTokenAndClearsCookie() {
        MockHttpServletRequest request = refreshRequest("logout-refresh-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(refreshCookieService.clear()).thenReturn(ResponseCookie.from(COOKIE_NAME, "")
                .httpOnly(true)
                .secure(false)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(Duration.ZERO)
                .build());

        service.logout(request, response);

        verify(refreshTokenService).revoke("logout-refresh-token");
        verify(refreshCookieService).clear();
        assertThat(response.getHeader("Set-Cookie")).contains(COOKIE_NAME);
        assertThat(response.getHeader("Set-Cookie")).contains("Max-Age=0");
    }

    @Test
    void refreshAndLogoutRequireMeridianRefreshHeader() {
        assertThatThrownBy(() -> service.refresh(new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1006"));
        assertThatThrownBy(() -> service.logout(new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1006"));
    }

    private MockHttpServletRequest loginRequest() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("User-Agent", "agent");
        return request;
    }

    private MockHttpServletRequest refreshRequest(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Meridian-Refresh", "1");
        request.setRemoteAddr("192.0.2.10");
        request.addHeader("User-Agent", "agent");
        request.setCookies(new Cookie(COOKIE_NAME, token));
        return request;
    }

    private ResponseCookie refreshCookie(String value, Duration maxAge) {
        return ResponseCookie.from(COOKIE_NAME, value)
                .httpOnly(true)
                .secure(false)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }
}
