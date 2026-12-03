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

import com.smartinventory.inventory.exception.ReservationCongestionException;
import com.smartinventory.inventory.warmup.WarmupContext;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

@Component
public class ReservationAdmission {

    private static final Logger log = LoggerFactory.getLogger(ReservationAdmission.class);

    private final ReservationProperties reservationProperties;
    private final MeterRegistry meterRegistry;

    private final Semaphore globalSemaphore;
    private final Map<String, Semaphore> skuSemaphores;
    private final AtomicLong lastWarnLogTime = new AtomicLong(0);

    @Autowired
    public ReservationAdmission(
            @Autowired(required = false) ReservationProperties reservationProperties,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this.reservationProperties = reservationProperties;
        this.meterRegistry = meterRegistry;
        int globalCap = reservationProperties != null ? reservationProperties.getMaxConcurrent() : 20;
        this.globalSemaphore = new Semaphore(globalCap, true);

        final int maxCapacity = 10000;
        this.skuSemaphores = new LinkedHashMap<>(128, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Semaphore> eldest) {
                return size() > maxCapacity;
            }
        };
    }

    public static class Permit implements AutoCloseable {
        private final Semaphore skuSemaphore;
        private final Semaphore globalSemaphore;

        public Permit(Semaphore skuSemaphore, Semaphore globalSemaphore) {
            this.skuSemaphore = skuSemaphore;
            this.globalSemaphore = globalSemaphore;
        }

        @Override
        public void close() {
            if (skuSemaphore != null) {
                skuSemaphore.release();
            }
            if (globalSemaphore != null) {
                globalSemaphore.release();
            }
        }
    }

    public Permit acquire(String rawSku) {
        String sku = (rawSku != null && !rawSku.isBlank()) ? rawSku.trim().toUpperCase() : "DEFAULT";
        int perSkuCap = reservationProperties != null ? reservationProperties.getPerSkuMaxConcurrent() : 10;

        Semaphore skuSemaphore;
        synchronized (skuSemaphores) {
            skuSemaphore = skuSemaphores.computeIfAbsent(sku, k -> new Semaphore(perSkuCap, true));
        }

        boolean skuAcquired = false;
        boolean globalAcquired = false;

        try {
            // Per-SKU check first (non-blocking tryAcquire)
            skuAcquired = skuSemaphore.tryAcquire();
            if (!skuAcquired) {
                recordCounter("inventory.reservation.rejected_congested", "sku", sku, "scope", "sku");
                logWarnThrottled(sku, "per-SKU permit exhausted");
                throw new ReservationCongestionException("High reservation load on SKU " + sku + ", please retry");
            }

            // Global check second (200 ms wait timeout)
            globalAcquired = globalSemaphore.tryAcquire(200, TimeUnit.MILLISECONDS);
            if (!globalAcquired) {
                recordCounter("inventory.reservation.rejected_congested", "sku", sku, "scope", "global");
                logWarnThrottled(sku, "global capacity timeout");
                throw new ReservationCongestionException("Global reservation capacity limit reached, please retry");
            }

            return new Permit(skuSemaphore, globalSemaphore);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            if (skuAcquired) {
                skuSemaphore.release();
            }
            throw new ReservationCongestionException("Reservation admission interrupted");
        } catch (ReservationCongestionException e) {
            if (skuAcquired && !globalAcquired) {
                skuSemaphore.release();
            }
            throw e;
        }
    }

    private void logWarnThrottled(String sku, String reason) {
        long now = System.currentTimeMillis();
        if (now - lastWarnLogTime.get() > 10000) {
            lastWarnLogTime.set(now);
            log.warn("Reservation admission control rejected request for SKU {}: {}", sku, reason);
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
