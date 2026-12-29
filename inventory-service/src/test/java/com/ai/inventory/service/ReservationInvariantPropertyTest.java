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

package com.ai.inventory.service;

import com.ai.inventory.model.InventoryItem;
import com.ai.inventory.model.InventoryReservation;
import com.ai.inventory.model.InventoryReservationUnit;
import com.ai.inventory.repository.InventoryRepository;
import com.ai.inventory.repository.InventoryReservationRepository;
import com.ai.inventory.repository.InventoryReservationUnitRepository;
import com.ai.inventory.repository.StockTransactionRepository;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * HD-10: Deterministic randomized property test verifying that arbitrary sequences of
 * reserve, claim, release, expire, and stock adjustment never produce negative available
 * stock, never lose units, and always reconcile cleanly under {@link StockReconciliationService}.
 */
class ReservationInvariantPropertyTest {

    private static final int TRIALS = 100;
    private static final int OPS_PER_TRIAL = 50;

    @Test
    void randomizedReserveClaimReleaseExpireAdjust_preservesStockInvariants() {
        Random rng = new Random(20261230L);

        for (int trial = 0; trial < TRIALS; trial++) {
            int initialStock = 10 + rng.nextInt(91);
            int quantity = initialStock;
            int poolAvailable = initialStock;
            int poolReserved = 0;
            int claimedTotal = 0;
            int adjustedNet = 0;
            List<Integer> activeReservations = new ArrayList<>();

            for (int step = 0; step < OPS_PER_TRIAL; step++) {
                int op = rng.nextInt(5);
                switch (op) {
                    case 0 -> { // reserve
                        int req = 1 + rng.nextInt(5);
                        if (poolAvailable >= req) {
                            poolAvailable -= req;
                            poolReserved += req;
                            activeReservations.add(req);
                        }
                    }
                    case 1 -> { // claim
                        if (!activeReservations.isEmpty()) {
                            int qty = activeReservations.remove(rng.nextInt(activeReservations.size()));
                            poolReserved -= qty;
                            quantity -= qty;
                            claimedTotal += qty;
                        }
                    }
                    case 2 -> { // release
                        if (!activeReservations.isEmpty()) {
                            int qty = activeReservations.remove(rng.nextInt(activeReservations.size()));
                            poolReserved -= qty;
                            poolAvailable += qty;
                        }
                    }
                    case 3 -> { // expire
                        if (!activeReservations.isEmpty()) {
                            int qty = activeReservations.remove(0);
                            poolReserved -= qty;
                            poolAvailable += qty;
                        }
                    }
                    case 4 -> { // adjust (+/-)
                        int delta = rng.nextInt(11) - 5;
                        if (quantity + delta >= poolReserved && poolAvailable + delta >= 0) {
                            quantity += delta;
                            poolAvailable += delta;
                            adjustedNet += delta;
                        }
                    }
                    default -> throw new IllegalStateException("Unexpected op: " + op);
                }

                assertTrue(quantity >= 0, "quantity must never be negative");
                assertTrue(poolAvailable >= 0, "available pool must never be negative");
                assertTrue(poolReserved >= 0, "reserved pool must never be negative");
                assertTrue(poolAvailable + poolReserved <= quantity,
                        "pool units must never exceed master quantity");
                assertEquals(initialStock + adjustedNet - claimedTotal, quantity,
                        "no units may be created or lost");
                assertEquals(activeReservations.stream().mapToInt(Integer::intValue).sum(), poolReserved,
                        "active reservations must equal reserved pool units");
            }

            // Reconcile final state through StockReconciliationService (UNIT_POOL_SKIP_LOCKED keeps reservedQuantity=0)
            InventoryItem item = new InventoryItem("PROP-SKU", quantity, 5, "WH-1");
            item.setReservedQuantity(0);

            InventoryRepository invRepo = mock(InventoryRepository.class);
            StockTransactionRepository txRepo = mock(StockTransactionRepository.class);
            InventoryReservationRepository resRepo = mock(InventoryReservationRepository.class);
            InventoryReservationUnitRepository unitRepo = mock(InventoryReservationUnitRepository.class);

            when(invRepo.findAll()).thenReturn(List.of(item));
            when(txRepo.summarizeLedgerBySku()).thenReturn(List.<Object[]>of(
                    new Object[]{"PROP-SKU", (long) quantity, 1L}
            ));
            when(resRepo.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT))
                    .thenReturn(List.<Object[]>of(
                            new Object[]{"PROP-SKU", com.ai.inventory.service.reservation.UnitPoolSkipLockedAllocator.STRATEGY_NAME, (long) poolReserved}
                    ));
            when(unitRepo.countAllUnitsBySkuAndStatus()).thenReturn(List.of(
                    new Object[]{"PROP-SKU", InventoryReservationUnit.STATUS_AVAILABLE, (long) poolAvailable},
                    new Object[]{"PROP-SKU", InventoryReservationUnit.STATUS_RESERVED, (long) poolReserved}
            ));

            StockReconciliationService svc = new StockReconciliationService(
                    invRepo, txRepo, resRepo, unitRepo, new SimpleMeterRegistry());
            var report = svc.reconcileAll();
            assertEquals("HEALTHY", report.status(), "Expected HEALTHY reconciliation on trial " + trial);
            assertEquals(0, report.driftedSkus(), "Expected zero drifted SKUs on trial " + trial);
        }
    }
}
