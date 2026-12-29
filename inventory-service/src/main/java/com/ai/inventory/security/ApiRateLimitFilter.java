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

import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-user (or per-IP for anonymous requests) token-bucket rate limiter for {@code /api/**}.
 * Health and actuator endpoints are exempt. Emits {@code 429 Too Many Requests} with a
 * {@code Retry-After} header and records rejected requests in Micrometer.
 */
@Component
public class ApiRateLimitFilter extends OncePerRequestFilter {

    public static final String REJECTED_METRIC = "inventory.api.rate_limit.rejected";

    private final boolean enabled;
    private final int capacity;
    private final long windowMs;
    private final MeterRegistry meterRegistry;
    private final Clock clock;
    private final Map<String, Bucket> buckets = new ConcurrentHashMap<>();

    @Autowired
    public ApiRateLimitFilter(
            @Value("${inventory.rate-limit.enabled:true}") boolean enabled,
            @Value("${inventory.rate-limit.capacity:120}") int capacity,
            @Value("${inventory.rate-limit.window-seconds:60}") long windowSeconds,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this(enabled, capacity, windowSeconds, meterRegistry, Clock.systemUTC());
    }

    public ApiRateLimitFilter(
            boolean enabled,
            int capacity,
            long windowSeconds,
            MeterRegistry meterRegistry,
            Clock clock) {
        this.enabled = enabled;
        this.capacity = Math.max(1, capacity);
        this.windowMs = Math.max(1L, windowSeconds) * 1000L;
        this.meterRegistry = meterRegistry;
        this.clock = clock != null ? clock : Clock.systemUTC();
    }

    private static final class Bucket {
        double tokens;
        long lastRefillMs;

        Bucket(double tokens, long lastRefillMs) {
            this.tokens = tokens;
            this.lastRefillMs = lastRefillMs;
        }
    }

    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!enabled) {
            return true;
        }
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        String path = (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) ? uri.substring(ctx.length()) : uri;
        return !path.startsWith("/api/");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String keyType = "ip";
        String key;
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken)
                && auth.getName() != null && !auth.getName().isBlank()) {
            keyType = "user";
            key = "user:" + auth.getName();
        } else {
            String remote = request.getRemoteAddr();
            key = "ip:" + (remote != null && !remote.isBlank() ? remote : "unknown");
        }

        long retryAfterSeconds = tryConsume(key);
        if (retryAfterSeconds > 0) {
            if (meterRegistry != null) {
                meterRegistry.counter(REJECTED_METRIC, "key_type", keyType).increment();
            }
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(retryAfterSeconds));
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write("{\"error\":\"TOO_MANY_REQUESTS\",\"message\":\"Rate limit exceeded. Please retry later.\"}");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private long tryConsume(String key) {
        long now = clock.millis();
        double refillRatePerMs = (double) capacity / (double) windowMs;
        long[] retryAfter = new long[1];

        buckets.compute(key, (k, existing) -> {
            Bucket b = existing != null ? existing : new Bucket(capacity, now);
            long elapsed = Math.max(0L, now - b.lastRefillMs);
            if (elapsed > 0) {
                b.tokens = Math.min(capacity, b.tokens + elapsed * refillRatePerMs);
                b.lastRefillMs = now;
            }
            if (b.tokens >= 1.0) {
                b.tokens -= 1.0;
                retryAfter[0] = 0L;
            } else {
                double missing = 1.0 - b.tokens;
                long waitMs = (long) Math.ceil(missing / refillRatePerMs);
                retryAfter[0] = Math.max(1L, (waitMs + 999L) / 1000L);
            }
            return b;
        });

        return retryAfter[0];
    }
}
