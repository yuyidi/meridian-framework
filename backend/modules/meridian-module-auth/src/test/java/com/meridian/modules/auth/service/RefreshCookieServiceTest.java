package com.meridian.modules.auth.service;

import com.meridian.platform.security.config.RefreshCookieProperties;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;

import static org.assertj.core.api.Assertions.assertThat;

class RefreshCookieServiceTest {

    private final RefreshCookieProperties properties = new RefreshCookieProperties(
            "meridian_refresh_token", "/api/auth", false
    );

    private final RefreshCookieService service = new RefreshCookieService(properties);

    @Test
    void createUsesConfiguredRefreshCookieRules() {
        ResponseCookie cookie = service.create("opaque-refresh-value", Duration.ofDays(7));

        assertThat(cookie.getName()).isEqualTo("meridian_refresh_token");
        assertThat(cookie.getValue()).isEqualTo("opaque-refresh-value");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isFalse();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
    }

    @Test
    void clearUsesZeroMaxAgeWithoutPreservingValue() {
        ResponseCookie cookie = service.clear();

        assertThat(cookie.getName()).isEqualTo("meridian_refresh_token");
        assertThat(cookie.getValue()).isEmpty();
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ZERO);
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isFalse();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
        assertThat(cookie.getPath()).isEqualTo("/api/auth");
    }
}
