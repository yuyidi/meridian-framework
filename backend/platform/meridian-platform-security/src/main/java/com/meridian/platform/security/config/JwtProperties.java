package com.meridian.platform.security.config;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.convert.DurationUnit;

@ConfigurationProperties(prefix = "meridian.security.jwt")
public record JwtProperties(
        String secret,
        String issuer,
        @DurationUnit(ChronoUnit.SECONDS) Duration accessTokenTtlSeconds,
        @DurationUnit(ChronoUnit.SECONDS) Duration refreshTokenTtlSeconds
) {
    public JwtProperties {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT secret must contain at least 32 bytes");
        }
        if (issuer == null || issuer.isBlank()) {
            throw new IllegalStateException("JWT issuer is required");
        }
        if (accessTokenTtlSeconds == null || accessTokenTtlSeconds.isNegative() || accessTokenTtlSeconds.isZero()) {
            throw new IllegalStateException("Access token TTL must be positive");
        }
        if (refreshTokenTtlSeconds == null || refreshTokenTtlSeconds.isNegative() || refreshTokenTtlSeconds.isZero()) {
            throw new IllegalStateException("Refresh token TTL must be positive");
        }
    }
}
