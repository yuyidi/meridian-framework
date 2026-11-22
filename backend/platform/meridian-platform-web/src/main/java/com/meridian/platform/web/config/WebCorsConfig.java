package com.meridian.platform.web.config;

import java.util.Arrays;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
@EnableConfigurationProperties(WebCorsProperties.class)
public class WebCorsConfig implements WebMvcConfigurer {
    private final WebCorsProperties webCorsProperties;

    public WebCorsConfig(WebCorsProperties webCorsProperties) {
        this.webCorsProperties = webCorsProperties;
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        WebCorsProperties properties = webCorsProperties;
        validate(properties);
        if (properties.allowedOrigins().length == 0) {
            return;
        }

        registry.addMapping("/**")
            .allowedOrigins(properties.allowedOrigins())
            .allowedMethods("GET", "POST", "PUT", "PATCH", "DELETE", "HEAD", "OPTIONS")
            .allowedHeaders(
                HttpHeaders.ACCEPT,
                HttpHeaders.AUTHORIZATION,
                HttpHeaders.CONTENT_TYPE,
                HttpHeaders.ORIGIN,
                "X-Requested-With"
            )
            .allowCredentials(Boolean.TRUE.equals(properties.allowCredentials()))
            .maxAge(3600);
    }

    public static void validate(WebCorsProperties properties) {
        boolean credentials = Boolean.TRUE.equals(properties.allowCredentials());
        boolean explicitOrigins = properties.allowedOrigins().length > 0
            && Arrays.stream(properties.allowedOrigins()).noneMatch(origin -> origin.contains("*"));
        if (credentials && !explicitOrigins) {
            throw new IllegalArgumentException("CORS credentials require explicit allowed origins");
        }
    }
}
