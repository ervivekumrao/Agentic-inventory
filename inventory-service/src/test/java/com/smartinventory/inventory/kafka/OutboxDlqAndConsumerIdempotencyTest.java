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
import com.smartinventory.inventory.controller.OutboxAdminController;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.ConsumedEventRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.concurrent.CompletableFuture;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SpringBootTest
@TestPropertySource(properties = "spring.kafka.listener.auto-startup=false")
class OutboxDlqAndConsumerIdempotencyTest {

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private ConsumedEventRepository consumedEventRepository;

    @Autowired
    private OutboxAdminController outboxAdminController;

    @Autowired
    private InventoryEventConsumer inventoryEventConsumer;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private KafkaTemplate<String, StockUpdateEvent> kafkaTemplate;

    @Test
    @WithMockUser(roles = "ADMIN")
    void replayDeadLetterAndConsumeIdempotently_shouldDeliverAndConsumeOnce() throws Exception {
        outboxEventRepository.deleteAll();
        consumedEventRepository.deleteAll();

        StockUpdateEvent stockEvent = new StockUpdateEvent("evt-dlq-101", "SKU-DLQ-9", 15, "IN");
        OutboxEvent deadEvent = new OutboxEvent(
                "INVENTORY",
                "SKU-DLQ-9",
                "IN",
                objectMapper.writeValueAsString(stockEvent)
        );
        deadEvent.setStatus(OutboxEvent.STATUS_DEAD_LETTER);
        deadEvent.setRetryCount(5);
        deadEvent = outboxEventRepository.save(deadEvent);

        when(kafkaTemplate.send(eq("inventory-stock-events"), eq("SKU-DLQ-9"), any(StockUpdateEvent.class)))
                .thenAnswer(inv -> {
                    StockUpdateEvent published = inv.getArgument(2);
                    // Simulate at-least-once duplicate delivery to consumer
                    assertTrue(inventoryEventConsumer.processEventIfNotDuplicate(published, InventoryEventConsumer.TOPIC, "test-group"));
                    assertFalse(inventoryEventConsumer.processEventIfNotDuplicate(published, InventoryEventConsumer.TOPIC, "test-group"));
                    return CompletableFuture.completedFuture(null);
                });

        var replayResponse = outboxAdminController.replayOne(deadEvent.getId());
        assertEquals(200, replayResponse.getStatusCode().value());

        OutboxEvent reloadedBeforeRelay = outboxEventRepository.findById(deadEvent.getId()).orElseThrow();
        assertEquals(OutboxEvent.STATUS_PENDING, reloadedBeforeRelay.getStatus());
        assertEquals(0, reloadedBeforeRelay.getRetryCount());

        OutboxRelayService relay = new OutboxRelayService(
                outboxEventRepository,
                kafkaTemplate,
                objectMapper,
                new SimpleMeterRegistry(),
                null,
                null
        );
        relay.relayPendingEvents();

        OutboxEvent afterRelay = outboxEventRepository.findById(deadEvent.getId()).orElseThrow();
        assertEquals(OutboxEvent.STATUS_SENT, afterRelay.getStatus());
        assertNotNull(afterRelay.getSentAt());
        assertEquals(1L, consumedEventRepository.count());
        assertTrue(consumedEventRepository.existsById("evt-dlq-101"));
        verify(kafkaTemplate, times(1)).send(eq("inventory-stock-events"), eq("SKU-DLQ-9"), any(StockUpdateEvent.class));
    }
}
