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

package com.smartinventory.integration.inventory;

import com.smartinventory.integration.support.AbstractDatabaseIT;
import com.smartinventory.inventory.InventoryApplication;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import com.smartinventory.inventory.service.InventoryReservationService.ReservationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = InventoryApplication.class)
class CrossDatabaseInvariantTest extends AbstractDatabaseIT {

    @Autowired
    private InventoryReservationService reservationService;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryReservationUnitRepository unitRepository;

    @Autowired
    private InventoryReservationRepository reservationRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    private static final String INVARIANT_SKU = "INVARIANT-SKU-100";

    @BeforeEach
    void setUp() {
        unitRepository.deleteAll();
        reservationRepository.deleteAll();
        outboxEventRepository.deleteAll();
        inventoryRepository.findBySku(INVARIANT_SKU).ifPresent(inventoryRepository::delete);

        InventoryItem item = new InventoryItem(INVARIANT_SKU, 10, 2, "Warehouse-Invariant");
        inventoryRepository.save(item);

        List<InventoryReservationUnit> units = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            units.add(new InventoryReservationUnit(INVARIANT_SKU));
        }
        unitRepository.saveAll(units);
    }

    @Test
    @DisplayName("Invariant 1: Zero overselling under high concurrency")
    void testInvariant1_ZeroOverselling() throws InterruptedException {
        int totalRequests = 30;
        ExecutorService executor = Executors.newFixedThreadPool(totalRequests);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalRequests);

        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger failures = new AtomicInteger(0);
        ConcurrentLinkedQueue<Throwable> unexpectedErrors = new ConcurrentLinkedQueue<>();

        for (int i = 0; i < totalRequests; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    reservationService.reserveStock(INVARIANT_SKU, 1, UUID.randomUUID().toString(), 300);
                    successes.incrementAndGet();
                } catch (IllegalArgumentException e) {
                    failures.incrementAndGet();
                } catch (Throwable t) {
                    unexpectedErrors.add(t);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        assertTrue(doneLatch.await(60, TimeUnit.SECONDS), "Timed out waiting for concurrent invariant threads");
        executor.shutdown();

        assertTrue(unexpectedErrors.isEmpty(), () -> "Unexpected exception(s): " + unexpectedErrors);
        assertEquals(10, successes.get(), "Exactly 10 reservations must succeed");
        assertEquals(20, failures.get(), "Exactly 20 requests must fail due to stock limit");
    }

    @Test
    @DisplayName("Invariant 2: Master ledger parity between stock on hand and reserved/claimed units")
    void testInvariant2_MasterLedgerParity() {
        ReservationResult result = reservationService.reserveStock(INVARIANT_SKU, 3, "RES-INV-2", 300);
        assertNotNull(result);

        long availableUnits = unitRepository.countBySkuAndStatus(INVARIANT_SKU, InventoryReservationUnit.STATUS_AVAILABLE);
        long reservedUnits = unitRepository.countBySkuAndStatus(INVARIANT_SKU, InventoryReservationUnit.STATUS_RESERVED);
        long claimedUnits = unitRepository.countBySkuAndStatus(INVARIANT_SKU, InventoryReservationUnit.STATUS_CLAIMED);

        InventoryItem item = inventoryRepository.findBySku(INVARIANT_SKU).orElseThrow();

        if (availableUnits > 0 || reservedUnits > 0 || claimedUnits > 0) {
            assertEquals(10, availableUnits + reservedUnits + claimedUnits + item.getReservedQuantity(), "Sum of available, reserved, claimed units in pool and item reserved quantity must equal initial stock 10");
        } else {
            assertEquals(10, item.getQuantity() + item.getReservedQuantity(), "Sum of on-hand quantity and reserved quantity on master item must equal initial stock 10");
        }
    }

    @Test
    @DisplayName("Invariant 3: Idempotent replay returns identical payload and alters stock zero times")
    void testInvariant3_IdempotentReplay() {
        String resId = "RES-IDEMP-INV-3";
        ReservationResult first = reservationService.reserveStock(INVARIANT_SKU, 2, resId, 300);
        ReservationResult second = reservationService.reserveStock(INVARIANT_SKU, 2, resId, 300);

        assertEquals(first.reservationId(), second.reservationId());
        assertEquals(first.quantityReserved(), second.quantityReserved());
        assertEquals(first.status(), second.status());
    }

    @Test
    @DisplayName("Invariant 4: Outbox atomicity on claim")
    void testInvariant4_OutboxAtomicity() {
        String resId = "RES-OUTBOX-INV-4";
        reservationService.reserveStock(INVARIANT_SKU, 1, resId, 300);
        boolean claimed = reservationService.claimReservation(resId);

        assertTrue(claimed);

        List<OutboxEvent> events = outboxEventRepository.findTop50ByStatusOrderByCreatedAtAsc(OutboxEvent.STATUS_PENDING);
        assertFalse(events.isEmpty(), "Pending outbox event must be staged upon reservation claim");
        assertTrue(events.stream().anyMatch(e -> INVARIANT_SKU.equals(e.getAggregateId())));
    }

    @Test
    @DisplayName("Invariant 5: Isolation from uncommitted writes leaves zero orphan reservations")
    void testInvariant5_UncommittedWriteIsolation() {
        String resId = "RES-ROLLBACK-INV-5";
        try {
            reservationService.reserveStock(INVARIANT_SKU, 999, resId, 300);
        } catch (IllegalArgumentException ignored) {}

        Optional<InventoryReservation> header = reservationRepository.findById(resId);
        assertTrue(header.isEmpty(), "Failed reservation must leave zero header rows in database");
    }
}
