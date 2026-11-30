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
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import com.smartinventory.inventory.warmup.WarmupContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class OutboxClaimTest {

    private InventoryReservationUnitRepository unitRepository;
    private InventoryReservationRepository reservationRepository;
    private InventoryRepository inventoryRepository;
    private StockTransactionRepository transactionRepository;
    private EventPublisher eventPublisher;
    private OutboxEventRepository outboxEventRepository;

    private InventoryReservationService service;

    @BeforeEach
    void setUp() {
        unitRepository = mock(InventoryReservationUnitRepository.class);
        reservationRepository = mock(InventoryReservationRepository.class);
        inventoryRepository = mock(InventoryRepository.class);
        transactionRepository = mock(StockTransactionRepository.class);
        eventPublisher = mock(EventPublisher.class);
        outboxEventRepository = mock(OutboxEventRepository.class);

        service = new InventoryReservationService(
                unitRepository,
                reservationRepository,
                inventoryRepository,
                transactionRepository,
                eventPublisher,
                outboxEventRepository,
                new ObjectMapper(),
                null
        );

        WarmupContext.setWarmupActive(false);
    }

    @AfterEach
    void tearDown() {
        WarmupContext.setWarmupActive(false);
    }

    @Test
    void testClaimReservation_SavesOutboxEventInSameTransaction() {
        String reservationId = "RES-CLAIM-456";
        String sku = "SKU-CLAIM";

        InventoryReservation reservation = new InventoryReservation(reservationId, sku, 2, Instant.now().plusSeconds(600));
        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(reservation));

        InventoryReservationUnit unit1 = new InventoryReservationUnit(sku);
        unit1.reserve(reservationId, Instant.now().plusSeconds(600));
        InventoryReservationUnit unit2 = new InventoryReservationUnit(sku);
        unit2.reserve(reservationId, Instant.now().plusSeconds(600));

        when(unitRepository.findByReservationId(reservationId)).thenReturn(List.of(unit1, unit2));

        InventoryItem item = new InventoryItem(sku, 20, 5, "A1");
        when(inventoryRepository.findBySku(sku)).thenReturn(Optional.of(item));
        when(inventoryRepository.decrementStockIfSufficient(sku, 2)).thenReturn(1);

        boolean claimed = service.claimReservation(reservationId, "user1", true);

        assertTrue(claimed);

        ArgumentCaptor<OutboxEvent> outboxCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository, times(1)).save(outboxCaptor.capture());

        OutboxEvent outboxEvent = outboxCaptor.getValue();
        assertNotNull(outboxEvent);
        assertEquals("INVENTORY", outboxEvent.getAggregateType());
        assertEquals(sku, outboxEvent.getAggregateId());
        assertEquals("RESERVATION_CLAIMED", outboxEvent.getEventType());
        assertTrue(outboxEvent.getPayload().contains(sku));
    }
}
