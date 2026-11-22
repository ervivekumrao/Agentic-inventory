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

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory implementation of AdmissionGate port for standalone tests and environments without Redis.
 */
@Service
@ConditionalOnProperty(name = "app.gate.provider", havingValue = "in-memory")
public class InMemoryAdmissionGate implements AdmissionGate {

    private static final Logger log = LoggerFactory.getLogger(InMemoryAdmissionGate.class);
    private final Map<String, Integer> tokenBuckets = new ConcurrentHashMap<>();

    public void setTokens(String sku, int tokens) {
        tokenBuckets.put(sku.toUpperCase(), tokens);
    }

    @Override
    public boolean tryAdmitRequest(String sku, int quantity) {
        String key = sku.toUpperCase();
        Integer current = tokenBuckets.get(key);
        if (current == null) {
            log.debug("InMemoryAdmissionGate admitting request for SKU {} (unregistered key)", sku);
            return true;
        }
        if (current >= quantity) {
            tokenBuckets.put(key, current - quantity);
            log.debug("InMemoryAdmissionGate granted request for SKU {}, remaining: {}", sku, current - quantity);
            return true;
        } else {
            log.warn("InMemoryAdmissionGate rejected request for SKU {}. Depleted!", sku);
            return false;
        }
    }
}
