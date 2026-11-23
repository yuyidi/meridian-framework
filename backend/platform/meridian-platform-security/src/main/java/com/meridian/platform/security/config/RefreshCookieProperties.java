package com.meridian.platform.security.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meridian.security.refresh-cookie")
public record RefreshCookieProperties(
        String name,
        String path,
        boolean secure
) {
    public RefreshCookieProperties {
        if (name == null || name.isBlank()) {
            throw new IllegalStateException("Refresh cookie name is required");
        }
        if (path == null || path.isBlank()) {
            throw new IllegalStateException("Refresh cookie path is required");
        }
    }
}
