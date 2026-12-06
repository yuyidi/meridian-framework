package com.meridian.modules.auth.service;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

@Configuration
@EnableConfigurationProperties(LoginThrottleProperties.class)
public class AuthClockConfig {
    @Bean
    public Clock meridianAuthClock() {
        return Clock.systemDefaultZone();
    }
}
