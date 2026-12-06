package com.meridian.modules.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;

@Service
public class LoginFailureThrottleService {
    private final LoginThrottleProperties properties;
    private final Clock clock;
    private final BoundedFailureWindow accountFailures;
    private final BoundedFailureWindow ipFailures;

    public LoginFailureThrottleService(LoginThrottleProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.accountFailures = new BoundedFailureWindow(properties.maxTrackedKeys());
        this.ipFailures = new BoundedFailureWindow(properties.maxTrackedKeys());
    }

    public synchronized boolean tryAcquireFailureAdmission(String username, String clientIp) {
        long now = clock.millis();
        if (!accountFailures.canAcquire(username, now, properties.window(), properties.accountFailureLimit())
                || !ipFailures.canAcquire(clientIp, now, properties.window(), properties.ipFailureLimit())) {
            return false;
        }
        accountFailures.acquire(username);
        ipFailures.acquire(clientIp);
        return true;
    }

    public synchronized void recordFailure(String username, String clientIp) {
        long now = clock.millis();
        accountFailures.completeFailure(username, now, properties.window(), properties.accountFailureLimit());
        ipFailures.completeFailure(clientIp, now, properties.window(), properties.ipFailureLimit());
    }

    public synchronized void recordSuccess(String username, String clientIp) {
        accountFailures.completeSuccess(username);
        ipFailures.release(clientIp);
    }

    public synchronized boolean isBlocked(String username, String clientIp) {
        long now = clock.millis();
        return accountFailures.isBlocked(username, now, properties.window(), properties.accountFailureLimit())
                || ipFailures.isBlocked(clientIp, now, properties.window(), properties.ipFailureLimit());
    }

    private static final class BoundedFailureWindow {
        private final int maxKeys;
        private final Map<String, AttemptState> failures = new LinkedHashMap<>();

        private BoundedFailureWindow(int maxKeys) {
            this.maxKeys = maxKeys;
        }

        private synchronized boolean canAcquire(String key, long now, Duration window, int limit) {
            AttemptState state = failures.get(key);
            if (state == null) {
                return true;
            }
            prune(state, now, window);
            return state.timestamps.size() + state.inFlight < limit;
        }

        private synchronized void acquire(String key) {
            failures.computeIfAbsent(key, ignored -> new AttemptState()).inFlight++;
            evictOldKeys();
        }

        private synchronized void completeFailure(
                String key,
                long now,
                Duration window,
                int limit
        ) {
            AttemptState state = failures.computeIfAbsent(key, ignored -> new AttemptState());
            if (state.inFlight > 0) {
                state.inFlight--;
            }
            prune(state, now, window);
            state.timestamps.addLast(now);
            while (state.timestamps.size() > limit) {
                state.timestamps.removeFirst();
            }
            evictOldKeys();
        }

        private synchronized void completeSuccess(String key) {
            AttemptState state = failures.get(key);
            if (state == null) {
                return;
            }
            if (state.inFlight > 0) {
                state.inFlight--;
            }
            state.timestamps.clear();
            if (state.inFlight == 0 && state.timestamps.isEmpty()) {
                failures.remove(key);
            }
        }

        private synchronized void release(String key) {
            AttemptState state = failures.get(key);
            if (state == null) {
                return;
            }
            if (state.inFlight > 0) {
                state.inFlight--;
            }
            if (state.inFlight == 0 && state.timestamps.isEmpty()) {
                failures.remove(key);
            }
        }

        private synchronized boolean isBlocked(String key, long now, Duration window, int limit) {
            AttemptState state = failures.get(key);
            if (state == null) {
                return false;
            }
            prune(state, now, window);
            return state.timestamps.size() + state.inFlight >= limit;
        }

        private void prune(AttemptState state, long now, Duration window) {
            long cutoff = now - window.toMillis();
            while (!state.timestamps.isEmpty() && state.timestamps.peekFirst() <= cutoff) {
                state.timestamps.removeFirst();
            }
        }

        private void evictOldKeys() {
            while (failures.size() > maxKeys) {
                Iterator<Map.Entry<String, AttemptState>> iterator = failures.entrySet().iterator();
                if (!iterator.hasNext()) {
                    return;
                }
                iterator.next();
                iterator.remove();
            }
        }

        private static final class AttemptState {
            private final ArrayDeque<Long> timestamps = new ArrayDeque<>();
            private int inFlight;
        }
    }
}
