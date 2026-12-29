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

import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ApiRateLimitFilterTest {

    private static final class MutableClock extends Clock {
        private final AtomicReference<Instant> now;

        MutableClock(Instant initial) {
            this.now = new AtomicReference<>(initial);
        }

        void advance(Duration d) {
            now.updateAndGet(t -> t.plus(d));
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
            return now.get();
        }
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returns429WithRetryAfterOnLimitExceeded_andRecordsMetric() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-30T00:00:00Z"));
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ApiRateLimitFilter filter = new ApiRateLimitFilter(true, 3, 60, registry, clock);

        for (int i = 0; i < 3; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/inventory");
            req.setRemoteAddr("10.0.0.5");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }

        MockHttpServletRequest blockedReq = new MockHttpServletRequest("GET", "/api/v1/inventory");
        blockedReq.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse blockedRes = new MockHttpServletResponse();
        filter.doFilter(blockedReq, blockedRes, new MockFilterChain());

        assertThat(blockedRes.getStatus()).isEqualTo(429);
        assertThat(blockedRes.getHeader(HttpHeaders.RETRY_AFTER)).isNotBlank();
        assertThat(registry.counter(ApiRateLimitFilter.REJECTED_METRIC, "key_type", "ip").count()).isEqualTo(1.0);

        clock.advance(Duration.ofSeconds(60));
        MockHttpServletRequest afterRefillReq = new MockHttpServletRequest("GET", "/api/v1/inventory");
        afterRefillReq.setRemoteAddr("10.0.0.5");
        MockHttpServletResponse afterRefillRes = new MockHttpServletResponse();
        filter.doFilter(afterRefillReq, afterRefillRes, new MockFilterChain());
        assertThat(afterRefillRes.getStatus()).isEqualTo(200);
    }

    @Test
    void isolatesAuthenticatedUsersOnSameIp() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-30T00:00:00Z"));
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        ApiRateLimitFilter filter = new ApiRateLimitFilter(true, 1, 60, registry, clock);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("alice", "pw", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        MockHttpServletResponse alice1 = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/inventory"), alice1, new MockFilterChain());
        assertThat(alice1.getStatus()).isEqualTo(200);

        MockHttpServletResponse alice2 = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/inventory"), alice2, new MockFilterChain());
        assertThat(alice2.getStatus()).isEqualTo(429);
        assertThat(registry.counter(ApiRateLimitFilter.REJECTED_METRIC, "key_type", "user").count()).isEqualTo(1.0);

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("bob", "pw", List.of(new SimpleGrantedAuthority("ROLE_USER"))));
        MockHttpServletResponse bob1 = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest("GET", "/api/v1/inventory"), bob1, new MockFilterChain());
        assertThat(bob1.getStatus()).isEqualTo(200);
    }

    @Test
    void exemptsHealthEndpoints() throws Exception {
        MutableClock clock = new MutableClock(Instant.parse("2026-12-30T00:00:00Z"));
        ApiRateLimitFilter filter = new ApiRateLimitFilter(true, 1, 60, null, clock);

        for (int i = 0; i < 5; i++) {
            MockHttpServletRequest req = new MockHttpServletRequest("GET", "/actuator/health");
            req.setRemoteAddr("10.0.0.9");
            MockHttpServletResponse res = new MockHttpServletResponse();
            filter.doFilter(req, res, new MockFilterChain());
            assertThat(res.getStatus()).isEqualTo(200);
        }
    }
}
