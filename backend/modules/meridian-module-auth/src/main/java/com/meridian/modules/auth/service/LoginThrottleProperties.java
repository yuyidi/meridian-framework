package com.meridian.modules.auth.service;

import java.time.Duration;
import java.util.List;
import java.time.temporal.ChronoUnit;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.boot.convert.DurationUnit;

@ConfigurationProperties(prefix = "meridian.security.login-throttle")
public record LoginThrottleProperties(
        @DefaultValue("5") int accountFailureLimit,
        @DefaultValue("20") int ipFailureLimit,
        @DefaultValue("900") @DurationUnit(ChronoUnit.SECONDS) Duration window,
        @DefaultValue("10000") int maxTrackedKeys,
        @DefaultValue("127.0.0.1,::1") List<String> trustedProxies
) {
    public LoginThrottleProperties {
        if (accountFailureLimit < 1) {
            throw new IllegalArgumentException("Account failure limit must be positive");
        }
        if (ipFailureLimit < 1) {
            throw new IllegalArgumentException("IP failure limit must be positive");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalArgumentException("Login throttle window must be positive");
        }
        if (maxTrackedKeys < 1) {
            throw new IllegalArgumentException("Login throttle key capacity must be positive");
        }
        if (trustedProxies == null) {
            trustedProxies = List.of();
        }
    }
}
