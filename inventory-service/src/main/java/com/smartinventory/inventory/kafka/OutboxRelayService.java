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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Background Transactional Outbox Relay:
 * Periodically polls unpublished or failed OutboxEvent records from the database
 * and reliably publishes them to Apache Kafka with at-least-once delivery semantics.
 */
import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.OutboxClaimDao;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class OutboxRelayService {

    private static final Logger log = LoggerFactory.getLogger(OutboxRelayService.class);
    private static final String TOPIC = "inventory-stock-events";

    private final OutboxEventRepository outboxEventRepository;
    private final KafkaTemplate<String, StockUpdateEvent> kafkaTemplate;
    private final ObjectMapper objectMapper;
    private final io.micrometer.core.instrument.MeterRegistry meterRegistry;
    private final OutboxClaimDao outboxClaimDao;
    private final DbCapabilityProbe capabilityProbe;

    @Autowired
    public OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, StockUpdateEvent> kafkaTemplate,
            ObjectMapper objectMapper,
            @Autowired(required = false) io.micrometer.core.instrument.MeterRegistry meterRegistry,
            @Autowired(required = false) OutboxClaimDao outboxClaimDao,
            @Autowired(required = false) DbCapabilityProbe capabilityProbe) {
        this.outboxEventRepository = outboxEventRepository;
        this.kafkaTemplate = kafkaTemplate;
        this.objectMapper = objectMapper != null ? objectMapper.copy() : new ObjectMapper();
        this.objectMapper.findAndRegisterModules();
        this.meterRegistry = meterRegistry;
        this.outboxClaimDao = outboxClaimDao;
        this.capabilityProbe = capabilityProbe;
    }

    public OutboxRelayService(
            OutboxEventRepository outboxEventRepository,
            KafkaTemplate<String, StockUpdateEvent> kafkaTemplate,
            ObjectMapper objectMapper) {
        this(outboxEventRepository, kafkaTemplate, objectMapper, null, null, null);
    }

    /**
     * Polls PENDING or FAILED events with parameterised skip-locked DAO and dispatches them to Kafka.
     */
    @Scheduled(fixedDelay = 2000)
    @SchedulerLock(name = "OutboxRelayService_relayPendingEvents", lockAtLeastFor = "1s", lockAtMostFor = "1m")
    @Transactional
    public void relayPendingEvents() {
        if (outboxEventRepository == null) {
            return;
        }

        List<OutboxEvent> pending = fetchPendingEvents(OutboxEvent.STATUS_PENDING, 50);
        if (pending.isEmpty()) {
            pending = fetchPendingEvents(OutboxEvent.STATUS_FAILED, 50);
        }

        if (pending.isEmpty()) {
            return;
        }

        log.debug("OutboxRelayService processing {} pending outbox events", pending.size());
        for (OutboxEvent event : pending) {
            try {
                StockUpdateEvent stockEvent = objectMapper.readValue(event.getPayload(), StockUpdateEvent.class);
                kafkaTemplate.send(TOPIC, event.getAggregateId(), stockEvent).get(5, java.util.concurrent.TimeUnit.SECONDS);
                event.markSent();
                outboxEventRepository.save(event);
                recordMetric("SENT");
                log.debug("Outbox event {} successfully relayed to Kafka for SKU: {}", event.getId(), event.getAggregateId());
            } catch (Exception e) {
                if (e instanceof com.fasterxml.jackson.core.JsonProcessingException) {
                    log.warn("Could not deserialize outbox event {}: {}. Marking as DEAD_LETTER.", event.getId(), e.getMessage());
                    event.setStatus(OutboxEvent.STATUS_DEAD_LETTER);
                    outboxEventRepository.save(event);
                    recordMetric("DEAD_LETTER");
                } else {
                    event.markFailed();
                    outboxEventRepository.save(event);
                    recordMetric(event.getStatus());
                    log.warn("Failed to relay outbox event {} (attempt {}): {}", event.getId(), event.getRetryCount(), e.getMessage());
                }
            }
        }
    }

    /**
     * Retention Purge Task: Cleans up SENT outbox event records older than 7 days.
     */
    @Scheduled(cron = "0 0 2 * * ?")
    @SchedulerLock(name = "OutboxRelayService_purgeOldSentEvents", lockAtLeastFor = "10s", lockAtMostFor = "10m")
    @Transactional
    public void purgeOldSentEvents() {
        if (outboxEventRepository == null) {
            return;
        }
        try {
            java.time.Instant cutoff = java.time.Instant.now().minus(java.time.Duration.ofDays(7));
            int deleted = outboxEventRepository.deleteSentEventsOlderThan(cutoff);
            log.info("Purged {} SENT outbox events older than 7 days", deleted);
        } catch (Exception e) {
            log.warn("Failed to purge old sent outbox events: {}", e.getMessage());
        }
    }

    private List<OutboxEvent> fetchPendingEvents(String status, int limit) {
        if (outboxClaimDao != null && capabilityProbe != null) {
            try {
                DbCapabilities caps = capabilityProbe.probeCapabilities();
                DatabaseType dbType = DatabaseType.fromString(caps.product());
                List<OutboxEvent> locked = outboxClaimDao.lockPendingOutboxEvents(status, limit, dbType);
                if (!locked.isEmpty()) {
                    return locked;
                }
            } catch (Exception e) {
                log.debug("OutboxClaimDao lock fallback note: {}", e.getMessage());
            }
        }
        return outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(status);
    }

    private void recordMetric(String status) {
        if (meterRegistry != null) {
            try {
                meterRegistry.counter("inventory.outbox.events.processed", "status", status).increment();
            } catch (Exception ignored) {}
        }
    }
}
