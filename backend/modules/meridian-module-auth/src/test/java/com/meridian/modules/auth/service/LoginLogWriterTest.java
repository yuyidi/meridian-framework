package com.meridian.modules.auth.service;

import com.meridian.modules.auth.entity.LoginLogEntity;
import com.meridian.modules.auth.mapper.LoginLogMapper;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;


import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.eq;
import static org.mockito.Mockito.isNull;
import static org.mockito.Mockito.same;
import static org.mockito.Mockito.verify;

class LoginLogWriterTest {
    private static final String DEGRADATION_MESSAGE =
            "Login audit log persistence failed (loginResult={}, failureReason={})";
    private static final LocalDateTime NOW_LOCAL = LocalDateTime.parse("2026-11-23T12:00:00");

    private final LoginLogMapper loginLogMapper = Mockito.mock(LoginLogMapper.class);
    private final Logger logger = Mockito.mock(Logger.class);
    private LoginLogWriter writer;

    @BeforeEach
    void setUp() {
        writer = new LoginLogWriter(
                loginLogMapper,
                Clock.fixed(Instant.parse("2026-11-23T12:00:00Z"), ZoneOffset.UTC),
                logger
        );
    }

    @Test
    void writesSanitizedSuccessMetadataWithoutSecrets() {
        writer.recordSuccess("admin", 1L, "192.0.2.10", "agent");

        ArgumentCaptor<LoginLogEntity> captor = ArgumentCaptor.forClass(LoginLogEntity.class);
        verify(loginLogMapper).insert(captor.capture());
        LoginLogEntity log = captor.getValue();
        assertThat(log.getUsername()).isEqualTo("admin");
        assertThat(log.getUserId()).isEqualTo(1L);
        assertThat(log.getLoginResult()).isEqualTo("SUCCESS");
        assertThat(log.getFailureReason()).isNull();
        assertThat(log.getIp()).isEqualTo("192.0.2.10");
        assertThat(log.getUserAgent()).isEqualTo("agent");
        assertThat(log.getLoginAt()).isEqualTo(NOW_LOCAL);
    }

    @Test
    void writesStableFailureReasonsWithoutUserIdForUnknownOrInvalidCredentials() {
        writer.recordFailure("unknown", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        writer.recordFailure("admin", "INVALID_CREDENTIALS", "192.0.2.10", "agent");
        writer.recordFailure("disabled", "USER_DISABLED", "192.0.2.10", "agent");

        ArgumentCaptor<LoginLogEntity> captor = ArgumentCaptor.forClass(LoginLogEntity.class);
        verify(loginLogMapper, Mockito.times(3)).insert(captor.capture());
        assertThat(captor.getAllValues())
                .extracting(LoginLogEntity::getFailureReason)
                .containsExactly("INVALID_CREDENTIALS", "INVALID_CREDENTIALS", "USER_DISABLED");
        assertThat(captor.getAllValues())
                .allSatisfy(log -> {
                    assertThat(log.getLoginResult()).isEqualTo("FAILED");
                    assertThat(log.getLoginAt()).isEqualTo(NOW_LOCAL);
                });
    }

    @Test
    void logTableFailureIsBestEffortAndReportsOnlyBoundedNonSensitiveContext() {
        RuntimeException persistenceFailure = new RuntimeException("login log table unavailable");
        doThrow(persistenceFailure).when(loginLogMapper).insert(any(LoginLogEntity.class));

        assertThatCode(() -> writer.recordSuccess(
                "admin", 1L, "192.0.2.10", "agent"
        )).doesNotThrowAnyException();
        assertThatCode(() -> writer.recordFailure(
                "admin", "INVALID_CREDENTIALS", "192.0.2.10", "agent"
        )).doesNotThrowAnyException();

        verify(logger).error(
                eq(DEGRADATION_MESSAGE),
                eq("SUCCESS"),
                isNull(),
                same(persistenceFailure)
        );
        verify(logger).error(
                eq(DEGRADATION_MESSAGE),
                eq("FAILED"),
                eq("INVALID_CREDENTIALS"),
                same(persistenceFailure)
        );
    }
}
