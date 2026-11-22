package com.meridian.platform.web.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "meridian.web.cors")
public record WebCorsProperties(String[] allowedOrigins, Boolean allowCredentials) {
    public WebCorsProperties {
        allowedOrigins = allowedOrigins == null ? new String[0] : allowedOrigins.clone();
    }

    public String[] allowedOrigins() {
        return allowedOrigins.clone();
    }
}
