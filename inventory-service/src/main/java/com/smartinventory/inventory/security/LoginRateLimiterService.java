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

package com.smartinventory.inventory.security;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Thread-safe rate limiter tracking failed login attempts per client key.
 * Enforces maximum allowed consecutive failed login attempts before temporary lockout.
 */
@Service
public class LoginRateLimiterService {

    private static final int MAX_FAILED_ATTEMPTS = 5;
    private static final long LOCK_TIME_DURATION_MS = 15 * 60 * 1000L; // 15 minutes

    private final Map<String, AttemptInfo> attemptsMap = new ConcurrentHashMap<>();

    private static class AttemptInfo {
        int count;
        long lastAttemptTime;

        AttemptInfo(int count, long lastAttemptTime) {
            this.count = count;
            this.lastAttemptTime = lastAttemptTime;
        }
    }

    public boolean isBlocked(String key) {
        if (key == null || key.isBlank()) {
            return false;
        }
        AttemptInfo info = attemptsMap.get(key);
        if (info == null) {
            return false;
        }
        long now = Instant.now().toEpochMilli();
        if (now - info.lastAttemptTime > LOCK_TIME_DURATION_MS) {
            attemptsMap.remove(key);
            return false;
        }
        return info.count >= MAX_FAILED_ATTEMPTS;
    }

    public void recordFailedAttempt(String key) {
        if (key == null || key.isBlank()) {
            return;
        }
        long now = Instant.now().toEpochMilli();
        attemptsMap.compute(key, (k, info) -> {
            if (info == null || (now - info.lastAttemptTime > LOCK_TIME_DURATION_MS)) {
                return new AttemptInfo(1, now);
            }
            return new AttemptInfo(info.count + 1, now);
        });
    }

    public void resetAttempts(String key) {
        if (key != null) {
            attemptsMap.remove(key);
        }
    }
}
