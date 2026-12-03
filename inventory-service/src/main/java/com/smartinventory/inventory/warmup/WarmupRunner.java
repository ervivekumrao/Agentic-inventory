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

package com.smartinventory.inventory.warmup;

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;

/**
 * Pre-Readiness In-Process JIT Warm-Up Runner.
 * Executes in-process reserve, claim, and release cycles in a rolled-back transaction
 * prior to flagging application readiness, driving HotSpot C2 JIT compilation
 * for hot code paths before receiving live user traffic.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WarmupRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(WarmupRunner.class);
    private static final String WARMUP_SKU = "WARMUP-SKU-999";

    private final InventoryReservationService reservationService;
    private final InventoryRepository inventoryRepository;
    private final com.smartinventory.inventory.repository.InventoryReservationUnitRepository unitRepository;
    private final TransactionTemplate transactionTemplate;

    @Value("${app.warmup.enabled:true}")
    private boolean enabled = true;

    @Value("${app.warmup.iterations:3}")
    private int iterations = 3;

    @Value("${app.warmup.max-duration:3s}")
    private Duration maxDuration = Duration.ofSeconds(3);

    public WarmupRunner(
            InventoryReservationService reservationService,
            InventoryRepository inventoryRepository,
            com.smartinventory.inventory.repository.InventoryReservationUnitRepository unitRepository,
            PlatformTransactionManager transactionManager) {
        this.reservationService = reservationService;
        this.inventoryRepository = inventoryRepository;
        this.unitRepository = unitRepository;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled) {
            log.info("🔥 In-process JIT warm-up is disabled (app.warmup.enabled=false).");
            return;
        }

        long startTime = System.currentTimeMillis();
        long maxMillis = maxDuration.toMillis();
        log.info("🔥 Starting pre-readiness JIT warm-up (iterations: {}, maxDuration: {}ms)...", iterations, maxMillis);

        try {
            WarmupContext.setWarmupActive(true);

            // 1. Seed warmup item in a short committed transaction to prevent pessimistic lock deadlocks
            transactionTemplate.executeWithoutResult(status -> {
                if (!inventoryRepository.existsBySku(WARMUP_SKU)) {
                    inventoryRepository.save(new InventoryItem(WARMUP_SKU, 1000, 10, "Warmup-Location"));
                }
            });

            // 2. Perform warm-up reserve and claim iterations
            for (int i = 0; i < iterations; i++) {
                if (System.currentTimeMillis() - startTime > maxMillis) {
                    log.warn("⚠️ Warm-up reached max duration cutoff ({}ms). Stopping warm-up loops.", maxMillis);
                    break;
                }

                String resId = "RES-WARMUP-" + i;
                try {
                    reservationService.reserveStock(WARMUP_SKU, 1, resId, 60, "WARMUP_USER");
                    reservationService.claimReservation(resId, "WARMUP_USER", true);
                } catch (Exception e) {
                    log.debug("Warmup loop iteration {} exception: {}", i, e.getMessage());
                }
            }

            long elapsed = System.currentTimeMillis() - startTime;
            log.info("🔥 Pre-readiness JIT warm-up completed successfully in {} ms.", elapsed);

        } catch (Exception e) {
            log.warn("⚠️ Non-fatal error in WarmupRunner execution: {}", e.getMessage());
        } finally {
            try {
                transactionTemplate.executeWithoutResult(status -> {
                    inventoryRepository.deleteBySku(WARMUP_SKU);
                    unitRepository.deleteBySku(WARMUP_SKU);
                });
            } catch (Exception ignored) {}
            WarmupContext.clear();
        }
    }
}
