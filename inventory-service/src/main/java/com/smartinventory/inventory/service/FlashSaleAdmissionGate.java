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

package com.smartinventory.inventory.service;

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Redis implementation of AdmissionGate port & token bucket filtering.
 * Atomically filters extreme flash-sale traffic before hitting database lock boundaries.
 * Enabled via `inventory.flash-sale.gate.enabled=true`.
 */
@Service
@ConditionalOnProperty(name = "inventory.flash-sale.gate.enabled", havingValue = "true")
public class FlashSaleAdmissionGate implements AdmissionGate {

    private static final Logger log = LoggerFactory.getLogger(FlashSaleAdmissionGate.class);
    private static final String REDIS_GATE_PREFIX = "flash_sale:tokens:";

    private final StringRedisTemplate redisTemplate;
    private final InventoryRepository inventoryRepository;

    @Value("${app.gate.on-error:open}")
    private String onErrorPolicy;

    @Autowired
    public FlashSaleAdmissionGate(
            @Autowired(required = false) StringRedisTemplate redisTemplate,
            InventoryRepository inventoryRepository) {
        this.redisTemplate = redisTemplate;
        this.inventoryRepository = inventoryRepository;
    }

    @Override
    public boolean tryAdmitRequest(String sku, int quantity) {
        if (redisTemplate == null) {
            return handleFallback(sku, "Redis template is unavailable");
        }

        String key = REDIS_GATE_PREFIX + sku.toUpperCase();
        try {
            Long tokens = redisTemplate.opsForValue().decrement(key, quantity);
            if (tokens == null) {
                syncTokensIfAbsent(sku);
                tokens = redisTemplate.opsForValue().decrement(key, quantity);
            }

            if (tokens != null && tokens >= 0) {
                log.debug("FlashSaleAdmissionGate granted admission for SKU: {}, tokens remaining: {}", sku, tokens);
                return true;
            } else {
                log.warn("FlashSaleAdmissionGate rejected admission for SKU: {}. Gate depleted!", sku);
                if (tokens != null) {
                    redisTemplate.opsForValue().increment(key, quantity);
                }
                return false;
            }
        } catch (Exception e) {
            return handleFallback(sku, e.getMessage());
        }
    }

    private boolean handleFallback(String sku, String reason) {
        boolean open = !"closed".equalsIgnoreCase(onErrorPolicy);
        if (open) {
            log.warn("AdmissionGate error for SKU {} ({}) - Policy [OPEN]: Admitting request to DB.", sku, reason);
            return true;
        } else {
            log.warn("AdmissionGate error for SKU {} ({}) - Policy [CLOSED]: Rejecting request to safeguard DB.", sku, reason);
            return false;
        }
    }

    public void syncTokensIfAbsent(String sku) {
        if (redisTemplate == null) {
            return;
        }

        InventoryItem item = inventoryRepository.findBySku(sku).orElse(null);
        int availableStock = item != null ? Math.max(0, item.getQuantity()) : 0;

        String key = REDIS_GATE_PREFIX + sku.toUpperCase();
        long baseTtlSeconds = 600;
        long jitterSeconds = ThreadLocalRandom.current().nextLong(-120, 120);
        Duration ttl = Duration.ofSeconds(baseTtlSeconds + jitterSeconds);

        try {
            Boolean set = redisTemplate.opsForValue().setIfAbsent(key, String.valueOf(availableStock), ttl);
            if (Boolean.TRUE.equals(set)) {
                log.info("FlashSaleAdmissionGate initialized Redis tokens for SKU {}: {} available", sku, availableStock);
            }
        } catch (Exception e) {
            log.warn("Failed to sync Redis admission tokens for SKU {}: {}", sku, e.getMessage());
        }
    }

    @Scheduled(fixedRate = 30000)
    @SchedulerLock(name = "FlashSaleAdmissionGate_reconcileAdmissionGateTokens", lockAtLeastFor = "5s", lockAtMostFor = "2m")
    public void reconcileAdmissionGateTokens() {
        if (redisTemplate == null) {
            return;
        }

        try {
            var items = inventoryRepository.findTop250By();
            for (InventoryItem item : items) {
                syncTokensIfAbsent(item.getSku());
            }
            log.debug("FlashSaleAdmissionGate finished non-overwriting token sync check for {} items", items.size());
        } catch (Exception e) {
            log.warn("Error during scheduled Redis token reconciliation: {}", e.getMessage());
        }
    }
}
