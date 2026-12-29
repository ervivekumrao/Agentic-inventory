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

import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Enforces baseline password strength rules for user creation and password changes.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;

    private static final Set<String> COMMON_PASSWORDS = Set.of(
            "password",
            "password1",
            "password12",
            "password123",
            "password1234",
            "12345678",
            "123456789",
            "1234567890",
            "qwerty123",
            "qwerty1234",
            "admin123",
            "admin1234",
            "letmein123",
            "welcome123",
            "changeme",
            "changeme123",
            "secret123",
            "secret1234",
            "iloveyou12",
            "monkey1234",
            "abc1234567"
    );

    private PasswordPolicy() {
    }

    /**
     * Validates a candidate password.
     *
     * @param password candidate password
     * @return empty if acceptable, otherwise a human-readable violation reason
     */
    public static Optional<String> validate(String password) {
        if (password == null || password.isBlank()) {
            return Optional.of("Password must not be blank");
        }
        if (password.length() < MIN_LENGTH) {
            return Optional.of("Password must be at least " + MIN_LENGTH + " characters long");
        }
        String normalized = password.trim().toLowerCase(Locale.ROOT);
        if (COMMON_PASSWORDS.contains(normalized)) {
            return Optional.of("Password is too common; choose a stronger password");
        }
        return Optional.empty();
    }
}
