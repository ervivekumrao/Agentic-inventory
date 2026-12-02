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

package com.smartinventory.inventory.config;

import com.smartinventory.inventory.warmup.WarmupContext;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class ReservationAdmissionFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(ReservationAdmissionFilter.class);

    private final ReservationProperties reservationProperties;
    private final MeterRegistry meterRegistry;

    private final Semaphore globalSemaphore;
    private final Map<String, Semaphore> skuSemaphores = new ConcurrentHashMap<>();
    private final AtomicLong lastWarnLogTime = new AtomicLong(0);

    @Autowired
    public ReservationAdmissionFilter(
            @Autowired(required = false) ReservationProperties reservationProperties,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this.reservationProperties = reservationProperties;
        this.meterRegistry = meterRegistry;
        int globalCap = reservationProperties != null ? reservationProperties.getMaxConcurrent() : 20;
        this.globalSemaphore = new Semaphore(globalCap, true);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.startsWith("/api/reservations") || path.startsWith("/api/inventory/reservations"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String sku = request.getParameter("sku");
        if (sku == null || sku.isBlank()) {
            sku = "DEFAULT";
        } else {
            sku = sku.trim().toUpperCase();
        }

        int perSkuCap = reservationProperties != null ? reservationProperties.getPerSkuMaxConcurrent() : 10;
        Semaphore skuSemaphore = skuSemaphores.computeIfAbsent(sku, k -> new Semaphore(perSkuCap, true));

        boolean globalAcquired = false;
        boolean skuAcquired = false;

        try {
            globalAcquired = globalSemaphore.tryAcquire(200, TimeUnit.MILLISECONDS);
            if (globalAcquired) {
                skuAcquired = skuSemaphore.tryAcquire(200, TimeUnit.MILLISECONDS);
            }

            if (!globalAcquired || !skuAcquired) {
                recordCounter("inventory.reservation.rejected_congested", "sku", sku);
                long now = System.currentTimeMillis();
                if (now - lastWarnLogTime.get() > 10000) {
                    lastWarnLogTime.set(now);
                    log.warn("Reservation admission control rejected request due to high congestion on SKU: {}", sku);
                }

                response.setStatus(429);
                response.setHeader("Retry-After", "1");
                response.setContentType("application/json");
                response.getWriter().write("{\"error\":\"RESERVATION_CONGESTION\",\"message\":\"High reservation load on SKU, please retry\"}");
                return;
            }

            filterChain.doFilter(request, response);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            response.setStatus(500);
        } finally {
            if (skuAcquired) {
                skuSemaphore.release();
            }
            if (globalAcquired) {
                globalSemaphore.release();
            }
        }
    }

    private void recordCounter(String metricName, String... tags) {
        if (WarmupContext.isWarmupActive()) {
            return;
        }
        if (meterRegistry != null) {
            try {
                meterRegistry.counter(metricName, tags).increment();
            } catch (Exception ignored) {}
        }
    }
}
