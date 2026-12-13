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
import java.util.Collection;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mockito;
import org.slf4j.Logger;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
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
    private final LoginThrottleProperties defaultThrottleProperties = new LoginThrottleProperties(
            100, 100, Duration.ofMinutes(15), 10000, List.of("127.0.0.1", "::1")
    );
    private final LoginFailureThrottleService loginFailureThrottleService = new LoginFailureThrottleService(
            defaultThrottleProperties,
            Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
    );
    private final ClientIpResolver clientIpResolver = new ClientIpResolver(defaultThrottleProperties);

    private LoginService loginService;
    private RefreshFlowService refreshFlowService;
    private LogoutService logoutService;
    private AuthCookieWriter authCookieWriter;

    @BeforeEach
    void setUp() {
        AuthorizationSnapshotFactory authorizationSnapshotFactory =
                new AuthorizationSnapshotFactory(permissionProvider);
        authCookieWriter = new AuthCookieWriter(refreshCookieService, jwtProperties, cookieProperties);
        loginService = new LoginService(
                userLoader,
                passwordEncoder,
                jwtTokenService,
                authorizationSnapshotFactory,
                refreshTokenService,
                authCookieWriter,
                loginLogWriter,
                transactionTemplate,
                loginFailureThrottleService,
                clientIpResolver
        );
        refreshFlowService = new RefreshFlowService(
                refreshTokenService,
                jwtTokenService,
                authorizationSnapshotFactory,
                authCookieWriter,
                transactionTemplate
        );
        logoutService = new LogoutService(refreshTokenService, authCookieWriter);
    }

    @Test
    void authorizationSnapshotMapsValidRolesAndPermissionsAndFiltersInvalidCodes() {
        when(permissionProvider.loadRoleCodes(1L))
                .thenReturn(Set.of("SUPER_ADMIN", "ROLE_INVALID", "invalid role"));
        when(permissionProvider.loadPermissions(1L))
                .thenReturn(Set.of("profile:self:view", "invalid:permission"));

        AuthorizationSnapshotFactory.AuthorizationSnapshot snapshot =
                new AuthorizationSnapshotFactory(permissionProvider).create(1L);

        assertThat(snapshot.roleCodes()).containsExactlyInAnyOrder(
                "SUPER_ADMIN", "ROLE_INVALID", "invalid role"
        );
        assertThat(snapshot.authorities()).containsExactlyInAnyOrder(
                "ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view"
        );
    }

    @Test
    void authCookieWriterWritesAndClearsRefreshCookies() {
        AuthCookieWriter cookieWriter =
                new AuthCookieWriter(refreshCookieService, jwtProperties, cookieProperties);
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));
        when(refreshCookieService.clear())
                .thenReturn(refreshCookie("", Duration.ZERO));
        MockHttpServletResponse response = new MockHttpServletResponse();

        cookieWriter.writeRefreshToken("opaque-refresh-token", response);
        cookieWriter.clearRefreshCookie(response);

        verify(refreshCookieService).create("opaque-refresh-token", Duration.ofSeconds(604800));
        verify(refreshCookieService).clear();
        assertThat(response.getHeaders("Set-Cookie")).hasSize(2);
        assertThat(response.getHeaders("Set-Cookie").get(0)).contains(COOKIE_NAME)
                .contains("opaque-refresh-token")
                .contains("Max-Age=604800");
        assertThat(response.getHeaders("Set-Cookie").get(1)).contains(COOKIE_NAME)
                .contains("Max-Age=0");
    }

    @Test
    void readRefreshTokenReturnsEmptyWhenNoCookiesArePresent() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThat(authCookieWriter.readRefreshToken(request)).isEmpty();
    }

    @Test
    void readRefreshTokenReturnsEmptyWhenRefreshCookieIsBlank() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie(COOKIE_NAME, "   "));

        assertThat(authCookieWriter.readRefreshToken(request)).isEmpty();
    }

    @Test
    void readRefreshTokenUsesFirstNonblankRefreshCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie(COOKIE_NAME, ""),
                new Cookie(COOKIE_NAME, "   "),
                new Cookie(COOKIE_NAME, "first-live-token"),
                new Cookie(COOKIE_NAME, "second-live-token")
        );

        assertThat(authCookieWriter.readRefreshToken(request))
                .contains("first-live-token");
    }

    @Test
    void readRefreshTokenIgnoresCookiesWithOtherNames() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie("other_cookie", "ignored-token"),
                new Cookie(COOKIE_NAME, "refresh-token")
        );

        assertThat(authCookieWriter.readRefreshToken(request)).contains("refresh-token");
    }

    @Test
    void loginSucceedsCommitsRefreshTokenThenSetsCookieAndRecordsSuccessLog() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(
                eq(1L), eq("admin"), argThat((Collection<String> authorities) -> Set.copyOf(authorities)
                                .equals(Set.of("ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view")))))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(permissionProvider.loadPermissions(1L)).thenReturn(Set.of("profile:self:view"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));

        MockHttpServletRequest request = loginRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        LoginResponse result = loginService.login(new LoginRequest("admin", "password"), request, response);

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
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(
                eq(1L), eq("admin"), argThat((Collection<String> authorities) -> Set.copyOf(authorities)
                                .equals(Set.of("ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view")))))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(permissionProvider.loadPermissions(1L)).thenReturn(Set.of("profile:self:view"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));

        LoginLogMapper degradedMapper = Mockito.mock(LoginLogMapper.class);
        Logger degradedLogger = Mockito.mock(Logger.class);
        RuntimeException persistenceFailure = new RuntimeException("login log table unavailable");
        doThrow(persistenceFailure).when(degradedMapper).insert(any(LoginLogEntity.class));
        LoginService serviceWithDegradedAuditLog = loginServiceWith(
                new LoginLogWriter(
                        degradedMapper,
                        Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC),
                        degradedLogger
                ),
                loginFailureThrottleService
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
        when(userLoader.findByUsernameForLogin("unknown")).thenReturn(Optional.empty());
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);

        assertThatThrownBy(() -> loginService.login(
                new LoginRequest("unknown", "password"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1001"));
        assertThatThrownBy(() -> loginService.login(
                new LoginRequest("admin", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1001"));

        verify(loginLogWriter).recordFailure("unknown", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        verify(loginLogWriter).recordFailure("admin", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        verify(refreshTokenService, never()).issue(any(), any(), any());
        verify(refreshCookieService, never()).create(any(), any());
    }

    @Test
    void concurrentFailedLoginsDoNotExceedAdmissionLimit() throws Exception {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        AtomicInteger passwordChecks = new AtomicInteger();
        when(passwordEncoder.matches("wrong", "encoded-password")).thenAnswer(invocation -> {
            passwordChecks.incrementAndGet();
            Thread.sleep(100);
            return false;
        });
        LoginFailureThrottleService lowLimitThrottle = new LoginFailureThrottleService(
                new LoginThrottleProperties(2, 5, Duration.ofMinutes(15), 10, List.of("127.0.0.1", "::1")),
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
        );
        LoginService throttledService = loginServiceWith(
                loginLogWriter,
                lowLimitThrottle
        );
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<BusinessException>> failures = new java.util.ArrayList<>();
            for (int attempt = 0; attempt < 10; attempt++) {
                failures.add(executor.submit(() -> {
                    start.await();
                    try {
                        throttledService.login(
                                new LoginRequest("admin", "wrong"),
                                loginRequest(),
                                new MockHttpServletResponse()
                        );
                        return null;
                    } catch (BusinessException exception) {
                        return exception;
                    }
                }));
            }
            start.countDown();

            int auth1001 = 0;
            int auth1007 = 0;
            for (Future<BusinessException> failure : failures) {
                BusinessException exception = failure.get(5, TimeUnit.SECONDS);
                if (exception.getErrorCode().getCode().equals("AUTH_1001")) {
                    auth1001++;
                }
                if (exception.getErrorCode().getCode().equals("AUTH_1007")) {
                    auth1007++;
                }
            }
            assertThat(passwordChecks.get()).isEqualTo(2);
            assertThat(auth1001).isEqualTo(2);
            assertThat(auth1007).isEqualTo(8);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void failedLoginCompletesAccountWindowAndWindowExpires() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);
        MutableClock clock = new MutableClock(Instant.EPOCH, ZoneOffset.UTC);
        LoginFailureThrottleService throttle = new LoginFailureThrottleService(
                new LoginThrottleProperties(2, 5, Duration.ofSeconds(10), 10, List.of("127.0.0.1", "::1")),
                clock
        );
        LoginService throttledService = loginServiceWith(loginLogWriter, throttle);

        assertThatThrownBy(() -> throttledService.login(
                new LoginRequest("admin", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(
                        exception.getErrorCode().getCode()).isEqualTo("AUTH_1001"));
        assertThatThrownBy(() -> throttledService.login(
                new LoginRequest("admin", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, exception -> assertThat(
                        exception.getErrorCode().getCode()).isEqualTo("AUTH_1001"));
        assertThat(throttle.isBlocked("admin", "192.0.2.10")).isTrue();

        clock.advance(Duration.ofSeconds(11));
        assertThat(throttle.isBlocked("admin", "192.0.2.10")).isFalse();

        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(
                eq(1L), eq("admin"), argThat((Collection<String> authorities) -> Set.copyOf(authorities)
                                .equals(Set.of("ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view")))))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(permissionProvider.loadPermissions(1L)).thenReturn(Set.of("profile:self:view"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        throttledService.login(new LoginRequest("admin", "password"), loginRequest(), new MockHttpServletResponse());

        assertThat(throttle.isBlocked("admin", "192.0.2.10")).isFalse();
    }

    @Test
    void failedLoginCompletesIpWindowAndWindowExpires() {
        AuthUser first = new AuthUser(1L, "alice", "encoded-password", "Alice", true);
        AuthUser second = new AuthUser(2L, "bob", "encoded-password", "Bob", true);
        when(userLoader.findByUsernameForLogin("alice")).thenReturn(Optional.of(first));
        when(userLoader.findByUsernameForLogin("bob")).thenReturn(Optional.of(second));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);
        MutableClock clock = new MutableClock(Instant.EPOCH, ZoneOffset.UTC);
        LoginFailureThrottleService throttle = new LoginFailureThrottleService(
                new LoginThrottleProperties(2, 2, Duration.ofSeconds(10), 10, List.of("127.0.0.1", "::1")),
                clock
        );
        LoginService throttledService = loginServiceWith(loginLogWriter, throttle);

        assertThatThrownBy(() -> throttledService.login(
                new LoginRequest("alice", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> throttledService.login(
                new LoginRequest("bob", "wrong"), loginRequest(), new MockHttpServletResponse()))
                .isInstanceOf(BusinessException.class);
        assertThat(throttle.isBlocked("carol", "192.0.2.10")).isTrue();

        clock.advance(Duration.ofSeconds(11));
        assertThat(throttle.isBlocked("carol", "192.0.2.10")).isFalse();
    }

    private LoginService loginServiceWith(
            LoginLogWriter loginLogWriter,
            LoginFailureThrottleService throttle
    ) {
        AuthorizationSnapshotFactory authorizationSnapshotFactory =
                new AuthorizationSnapshotFactory(permissionProvider);
        AuthCookieWriter cookieWriter =
                new AuthCookieWriter(refreshCookieService, jwtProperties, cookieProperties);
        return new LoginService(
                userLoader,
                passwordEncoder,
                jwtTokenService,
                authorizationSnapshotFactory,
                refreshTokenService,
                cookieWriter,
                loginLogWriter,
                transactionTemplate,
                throttle,
                clientIpResolver
        );
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final java.time.ZoneId zone;

        private MutableClock(Instant instant, java.time.ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public java.time.ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }

    @Test
    void loginUsesLockedUserLookupInsideRefreshTokenTransaction() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);
        when(jwtTokenService.issueAccessToken(
                eq(1L), eq("admin"), argThat((Collection<String> authorities) -> Set.copyOf(authorities)
                                .equals(Set.of("ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view")))))
                .thenReturn(new JwtTokenService.IssuedToken("access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(permissionProvider.loadPermissions(1L)).thenReturn(Set.of("profile:self:view"));
        when(refreshTokenService.issue(1L, "192.0.2.10", "agent"))
                .thenReturn(new IssuedRefreshToken(10L, "opaque-refresh-token"));
        when(refreshCookieService.create("opaque-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("opaque-refresh-token", Duration.ofSeconds(604800)));
        TransactionStatus transaction = Mockito.mock(TransactionStatus.class);
        when(transactionManager.getTransaction(any())).thenReturn(transaction);

        loginService.login(new LoginRequest("admin", "password"), loginRequest(), new MockHttpServletResponse());

        InOrder ordered = inOrder(transactionManager, userLoader, refreshTokenService);
        ordered.verify(transactionManager).getTransaction(any());
        ordered.verify(userLoader).findByUsernameForLogin("admin");
        ordered.verify(refreshTokenService).issue(1L, "192.0.2.10", "agent");
        ordered.verify(transactionManager).commit(transaction);
    }

    @Test
    void loginIsThrottledAfterRepeatedFailures() {
        AuthUser user = new AuthUser(1L, "admin", "encoded-password", "Administrator", true);
        when(userLoader.findByUsernameForLogin("admin")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);
        LoginFailureThrottleService lowLimitThrottle = new LoginFailureThrottleService(
                new LoginThrottleProperties(2, 5, Duration.ofMinutes(15), 10, List.of("127.0.0.1", "::1")),
                Clock.fixed(Instant.EPOCH, ZoneOffset.UTC)
        );
        LoginService throttledService = loginServiceWith(
                loginLogWriter,
                lowLimitThrottle
        );

        for (int attempt = 0; attempt < 2; attempt++) {
            assertThatThrownBy(() -> throttledService.login(
                    new LoginRequest("admin", "wrong"),
                    loginRequest(),
                    new MockHttpServletResponse()
            )).isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                    error.getErrorCode().getCode()).isEqualTo("AUTH_1001"));
        }

        assertThatThrownBy(() -> throttledService.login(
                new LoginRequest("admin", "wrong"),
                loginRequest(),
                new MockHttpServletResponse()
        )).isInstanceOfSatisfying(BusinessException.class, error -> {
            assertThat(error.getErrorCode().getCode()).isEqualTo("AUTH_1007");
            assertThat(error.getStatus()).isEqualTo(429);
        });

        verify(userLoader, Mockito.times(2)).findByUsernameForLogin("admin");
        verify(passwordEncoder, Mockito.times(2)).matches("wrong", "encoded-password");
    }

    @Test
    void loginRejectsDisabledUserWithAuth1005() {
        when(userLoader.findByUsernameForLogin("disabled")).thenReturn(Optional.of(new AuthUser(
                2L, "disabled", "encoded-password", "Disabled User", false
        )));
        when(passwordEncoder.matches("password", "encoded-password")).thenReturn(true);

        assertThatThrownBy(() -> loginService.login(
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
        when(jwtTokenService.issueAccessToken(
                eq(1L), eq("admin"), argThat((Collection<String> authorities) -> Set.copyOf(authorities)
                                .equals(Set.of("ROLE_SUPER_ADMIN", "PERMISSION_profile:self:view")))))
                .thenReturn(new JwtTokenService.IssuedToken("new-access-token", Instant.parse("2026-11-23T14:00:00Z")));
        when(jwtTokenService.accessTtlSeconds()).thenReturn(7200L);
        when(permissionProvider.loadRoleCodes(1L)).thenReturn(Set.of("SUPER_ADMIN"));
        when(permissionProvider.loadPermissions(1L)).thenReturn(Set.of("profile:self:view"));
        when(refreshCookieService.create("new-refresh-token", Duration.ofSeconds(604800)))
                .thenReturn(refreshCookie("new-refresh-token", Duration.ofSeconds(604800)));

        MockHttpServletResponse response = new MockHttpServletResponse();
        var result = refreshFlowService.refresh(request, response);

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
        when(jwtTokenService.issueAccessToken(eq(1L), eq("admin"), any())).thenThrow(responseFailure);

        assertThatThrownBy(() -> refreshFlowService.refresh(request, new MockHttpServletResponse()))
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

        assertThatThrownBy(() -> refreshFlowService.refresh(request, new MockHttpServletResponse()))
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

        logoutService.logout(request, response);

        verify(refreshTokenService).revoke("logout-refresh-token");
        verify(refreshCookieService).clear();
        assertThat(response.getHeader("Set-Cookie")).contains(COOKIE_NAME);
        assertThat(response.getHeader("Set-Cookie")).contains("Max-Age=0");
    }

    @Test
    void refreshAndLogoutRequireMeridianRefreshHeader() {
        assertThatThrownBy(() -> refreshFlowService.refresh(new MockHttpServletRequest(), new MockHttpServletResponse()))
                .isInstanceOfSatisfying(BusinessException.class, error -> assertThat(
                        error.getErrorCode().getCode()).isEqualTo("AUTH_1006"));
        assertThatThrownBy(() -> logoutService.logout(new MockHttpServletRequest(), new MockHttpServletResponse()))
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
