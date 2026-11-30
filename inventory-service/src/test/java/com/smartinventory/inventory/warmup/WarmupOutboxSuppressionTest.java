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

import com.smartinventory.inventory.kafka.EventPublisher;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class WarmupOutboxSuppressionTest {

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
                null,
                null
        );

        WarmupContext.setWarmupActive(true);
    }

    @AfterEach
    void tearDown() {
        WarmupContext.setWarmupActive(false);
    }

    @Test
    void testWarmupActive_SuppressesOutboxAndKafkaEvents() {
        String reservationId = "RES-WARMUP-123";
        String sku = "SKU-WARMUP";

        InventoryReservation reservation = new InventoryReservation(reservationId, sku, 1, Instant.now().plusSeconds(600));
        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(reservation));

        InventoryReservationUnit unit = new InventoryReservationUnit(sku);
        unit.reserve(reservationId, Instant.now().plusSeconds(600));
        when(unitRepository.findByReservationId(reservationId)).thenReturn(List.of(unit));

        InventoryItem item = new InventoryItem(sku, 10, 2, "A1");
        when(inventoryRepository.findBySku(sku)).thenReturn(Optional.of(item));
        when(inventoryRepository.decrementStockIfSufficient(sku, 1)).thenReturn(1);

        service.claimReservation(reservationId, null, true);

        verify(outboxEventRepository, never()).save(any());
        verify(eventPublisher, never()).sendStockUpdateEvent(any());
    }
}
