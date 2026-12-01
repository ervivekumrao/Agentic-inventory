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

import com.smartinventory.inventory.controller.AuthController;
import com.smartinventory.inventory.dto.AuthRequest;
import com.smartinventory.inventory.exception.RateLimitExceededException;
import com.smartinventory.inventory.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginRateLimiterTest {

    private LoginRateLimiterService rateLimiterService;
    private AuthenticationManager authenticationManager;
    private JwtTokenProvider tokenProvider;
    private AuthController authController;

    @BeforeEach
    void setUp() {
        rateLimiterService = new LoginRateLimiterService();
        authenticationManager = mock(AuthenticationManager.class);
        tokenProvider = mock(JwtTokenProvider.class);
        authController = new AuthController(authenticationManager, tokenProvider, rateLimiterService);
    }

    @Test
    void testRateLimitingLocksAccountAfterFiveFailedAttempts() {
        String key = "127.0.0.1:admin";
        assertThat(rateLimiterService.isBlocked(key)).isFalse();

        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Invalid password"));
        AuthRequest loginRequest = new AuthRequest("admin", "wrongpassword");

        // 5 consecutive failed login attempts
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authController.authenticateUser(loginRequest))
                    .isInstanceOf(BadCredentialsException.class);
        }

        // 6th attempt should throw RateLimitExceededException
        assertThatThrownBy(() -> authController.authenticateUser(loginRequest))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Too many failed login attempts");
    }
}
