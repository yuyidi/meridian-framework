package com.meridian.modules.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class LoginFailureThrottleServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-07T00:00:00Z");

    private final MutableClock clock = new MutableClock(NOW, ZoneOffset.UTC);
    private final LoginFailureThrottleService service = new LoginFailureThrottleService(
            new LoginThrottleProperties(3, 5, Duration.ofMinutes(15), 10, List.of("127.0.0.1", "::1")),
            clock
    );

    @Test
    void blocksAccountAfterConfiguredFailureLimit() {
        for (int attempt = 0; attempt < 3; attempt++) {
            service.recordFailure("alice", "192.0.2.10");
        }

        assertThat(service.isBlocked("alice", "192.0.2.10")).isTrue();
        assertThat(service.isBlocked("bob", "192.0.2.10")).isFalse();
    }

    @Test
    void blocksIpAddressAfterConfiguredFailureLimit() {
        for (int attempt = 0; attempt < 5; attempt++) {
            service.recordFailure("user-" + attempt, "192.0.2.10");
        }

        assertThat(service.isBlocked("new-user", "192.0.2.10")).isTrue();
        assertThat(service.isBlocked("new-user", "192.0.2.11")).isFalse();
    }

    @Test
    void windowExpiresAndUnblocksKey() {
        for (int attempt = 0; attempt < 3; attempt++) {
            service.recordFailure("alice", "192.0.2.10");
        }
        clock.advance(Duration.ofMinutes(16));

        assertThat(service.isBlocked("alice", "192.0.2.10")).isFalse();
    }

    @Test
    void successfulLoginClearsAccountWindowOnly() {
        service.recordFailure("alice", "192.0.2.10");
        service.recordFailure("alice", "192.0.2.10");
        service.recordSuccess("alice", "192.0.2.10");

        assertThat(service.isBlocked("alice", "192.0.2.10")).isFalse();

        service.recordFailure("alice", "192.0.2.10");
        service.recordFailure("alice", "192.0.2.10");
        assertThat(service.isBlocked("alice", "192.0.2.10")).isFalse();
    }

    @Test
    void concurrentAdmissionsDoNotExceedConfiguredLimit() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(10);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> admissions = new java.util.ArrayList<>();
            for (int attempt = 0; attempt < 10; attempt++) {
                admissions.add(executor.submit(() -> {
                    start.await();
                    return service.tryAcquireFailureAdmission("alice", "192.0.2.10");
                }));
            }
            start.countDown();

            long admitted = 0;
            for (Future<Boolean> admission : admissions) {
                if (admission.get(5, TimeUnit.SECONDS)) {
                    admitted++;
                }
            }
            assertThat(admitted).isEqualTo(3);
        } finally {
            executor.shutdownNow();
        }
    }

    private static final class MutableClock extends Clock {
        private Instant instant;
        private final ZoneId zone;

        private MutableClock(Instant instant, ZoneId zone) {
            this.instant = instant;
            this.zone = zone;
        }

        private void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return zone;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return new MutableClock(instant, zone);
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
