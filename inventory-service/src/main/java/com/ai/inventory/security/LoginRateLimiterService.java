/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.ai.inventory.security;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe rate limiter tracking failed login attempts per client and username key.
 * Enforces temporary lockout after consecutive failures with an exponentially growing delay.
 */
@Service
public class LoginRateLimiterService {

    static final int MAX_FAILED_ATTEMPTS = 5;
    static final long BASE_LOCK_DURATION_MS = 60 * 1000L;      // 1 minute at threshold
    static final long MAX_LOCK_DURATION_MS = 15 * 60 * 1000L;  // capped at 15 minutes

    private final Clock clock;
    private final Map<String, AttemptInfo> attemptsMap = new ConcurrentHashMap<>();

    public LoginRateLimiterService() {
        this(Clock.systemUTC());
    }

    public LoginRateLimiterService(Clock clock) {
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    private static class AttemptInfo {
        final int count;
        final long lastAttemptTime;
        final long lockedUntil;

        AttemptInfo(int count, long lastAttemptTime, long lockedUntil) {
            this.count = count;
            this.lastAttemptTime = lastAttemptTime;
            this.lockedUntil = lockedUntil;
        }
    }

    static long computeLockDurationMs(int failedCount) {
        if (failedCount < MAX_FAILED_ATTEMPTS) {
            return 0L;
        }
        int exponent = Math.min(failedCount - MAX_FAILED_ATTEMPTS, 4);
        long delay = BASE_LOCK_DURATION_MS * (1L << exponent);
        return Math.min(delay, MAX_LOCK_DURATION_MS);
    }

    public boolean isBlocked(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        AttemptInfo info = attemptsMap.get(key);
        if (info == null) {
            return false;
        }
        long now = clock.millis();
        if (info.count >= MAX_FAILED_ATTEMPTS) {
            if (now >= info.lockedUntil) {
                attemptsMap.remove(key);
                return false;
            }
            return true;
        }
        if (now - info.lastAttemptTime > MAX_LOCK_DURATION_MS) {
            attemptsMap.remove(key);
        }
        return false;
    }

    public void recordFailedAttempt(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        long now = clock.millis();
        attemptsMap.compute(key, (k, info) -> {
            if (info == null || (now - info.lastAttemptTime > MAX_LOCK_DURATION_MS)) {
                return new AttemptInfo(1, now, 0L);
            }
            int nextCount = info.count + 1;
            long lockDuration = computeLockDurationMs(nextCount);
            long lockedUntil = lockDuration > 0 ? now + lockDuration : 0L;
            return new AttemptInfo(nextCount, now, lockedUntil);
        });
    }

    public void resetAttempts(String key) {
        if (key != null) {
            attemptsMap.remove(key);
        }
    }
}
