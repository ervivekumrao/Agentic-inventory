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

package com.smartinventory.inventory.kafka;

import com.smartinventory.inventory.model.ConsumedEvent;
import com.smartinventory.inventory.repository.ConsumedEventRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Idempotent Kafka event consumer backed by the persistent `consumed_events` deduplication table (T5.3).
 */
@Service
public class InventoryEventConsumer {

    private static final Logger log = LoggerFactory.getLogger(InventoryEventConsumer.class);
    public static final String TOPIC = "inventory-stock-events";

    private final ConsumedEventRepository consumedEventRepository;
    private final MeterRegistry meterRegistry;
    private final AtomicLong processedCount = new AtomicLong(0);

    @Value("${inventory.kafka.consumer.group:inventory-events-auditor}")
    private String consumerGroup = "inventory-events-auditor";

    @Autowired
    public InventoryEventConsumer(
            ConsumedEventRepository consumedEventRepository,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this.consumedEventRepository = consumedEventRepository;
        this.meterRegistry = meterRegistry;
    }

    public InventoryEventConsumer(ConsumedEventRepository consumedEventRepository) {
        this(consumedEventRepository, null);
    }

    @KafkaListener(
            topics = TOPIC,
            groupId = "${inventory.kafka.consumer.group:inventory-events-auditor}",
            autoStartup = "${inventory.kafka.consumer.enabled:false}"
    )
    @Transactional
    public void consumeStockEvent(StockUpdateEvent event) {
        processEventIfNotDuplicate(event, TOPIC, consumerGroup);
    }

    @Transactional
    public boolean processEventIfNotDuplicate(StockUpdateEvent event, String topic, String group) {
        if (event == null) {
            return false;
        }
        String eventId = event.getEventId();
        if (eventId == null || eventId.isBlank()) {
            log.warn("Received StockUpdateEvent without eventId for SKU={}; skipping idempotency insert", event.getSku());
            return false;
        }

        if (consumedEventRepository.existsById(eventId)) {
            log.debug("Duplicate Kafka event ignored [eventId={}, topic={}, group={}]", eventId, topic, group);
            recordMetric("duplicate");
            return false;
        }

        String hash = sha256(event.getSku() + ":" + event.getQuantity() + ":" + event.getEventType());
        try {
            consumedEventRepository.saveAndFlush(new ConsumedEvent(eventId, topic, group, hash));
            processedCount.incrementAndGet();
            recordMetric("processed");
            log.info("Idempotently consumed StockUpdateEvent [eventId={}, sku={}, qty={}, type={}]",
                    eventId, event.getSku(), event.getQuantity(), event.getEventType());
            return true;
        } catch (DataIntegrityViolationException duplicateRace) {
            log.debug("Concurrent duplicate Kafka event ignored [eventId={}]", eventId);
            recordMetric("duplicate");
            return false;
        }
    }

    public long getProcessedCount() {
        return processedCount.get();
    }

    private void recordMetric(String status) {
        if (meterRegistry != null) {
            try {
                meterRegistry.counter("inventory.kafka.consumer.events", "status", status).increment();
            } catch (Exception ignored) {}
        }
    }

    private static String sha256(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (Exception e) {
            return null;
        }
    }
}
