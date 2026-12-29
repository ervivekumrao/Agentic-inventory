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

import com.ai.inventory.controller.AuthController;
import com.ai.inventory.dto.AuthRequest;
import com.ai.inventory.exception.RateLimitExceededException;
import com.ai.inventory.security.jwt.JwtTokenProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoginRateLimiterTest {

    private MutableClock clock;
    private LoginRateLimiterService rateLimiterService;
    private AuthenticationManager authenticationManager;
    private JwtTokenProvider tokenProvider;
    private AuthController authController;

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> current;

        MutableClock(Instant initial) {
            this.current = new AtomicReference<>(initial);
        }

        void advance(Duration duration) {
            current.updateAndGet(now -> now.plus(duration));
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current.get();
        }
    }

    @BeforeEach
    void setUp() {
        clock = new MutableClock(Instant.parse("2026-12-30T00:00:00Z"));
        rateLimiterService = new LoginRateLimiterService(clock);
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
                    .isInstanceOf(BadCredentialsException.class)
                    .hasMessage("Invalid username or password");
        }

        // 6th attempt should throw RateLimitExceededException
        assertThatThrownBy(() -> authController.authenticateUser(loginRequest))
                .isInstanceOf(RateLimitExceededException.class)
                .hasMessageContaining("Too many failed login attempts");
    }

    @Test
    void testPerUsernameLockoutBlocksAcrossDifferentIps() {
        when(authenticationManager.authenticate(any())).thenThrow(new BadCredentialsException("Wrong password"));
        AuthRequest loginRequest = new AuthRequest("alice", "wrongpassword");

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest();
            req.setRemoteAddr("10.0.0." + (i + 1));
            assertThatThrownBy(() -> authController.authenticateUser(loginRequest, req, null))
                    .isInstanceOf(BadCredentialsException.class);
        }

        MockHttpServletRequest newIpReq = new MockHttpServletRequest();
        newIpReq.setRemoteAddr("192.168.1.99");
        assertThatThrownBy(() -> authController.authenticateUser(loginRequest, newIpReq, null))
                .isInstanceOf(RateLimitExceededException.class);
    }

    @Test
    void testUnlockAfterGrowingDelay() {
        String key = "user:bob";
        for (int i = 0; i < 5; i++) {
            rateLimiterService.recordFailedAttempt(key);
        }
        assertThat(rateLimiterService.isBlocked(key)).isTrue();
        assertThat(LoginRateLimiterService.computeLockDurationMs(5)).isEqualTo(60_000L);
        assertThat(LoginRateLimiterService.computeLockDurationMs(6)).isEqualTo(120_000L);
        assertThat(LoginRateLimiterService.computeLockDurationMs(9)).isEqualTo(15 * 60_000L);
        assertThat(LoginRateLimiterService.computeLockDurationMs(12)).isEqualTo(15 * 60_000L);

        clock.advance(Duration.ofSeconds(59));
        assertThat(rateLimiterService.isBlocked(key)).isTrue();

        clock.advance(Duration.ofSeconds(2));
        assertThat(rateLimiterService.isBlocked(key)).isFalse();
    }

    @Test
    void testUnknownUserAndWrongPasswordReturnSameGenericMessage() {
        org.mockito.Mockito.doThrow(new UsernameNotFoundException("User does not exist: ghost"))
                .when(authenticationManager).authenticate(any());
        assertThatThrownBy(() -> authController.authenticateUser(new AuthRequest("ghost", "whatever1234")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid username or password");

        org.mockito.Mockito.doThrow(new BadCredentialsException("Bad password for alice"))
                .when(authenticationManager).authenticate(any());
        assertThatThrownBy(() -> authController.authenticateUser(new AuthRequest("alice", "wrongpass123")))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage("Invalid username or password");
    }
}
