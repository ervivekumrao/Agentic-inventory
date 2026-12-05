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
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.StockReconciliationService.ReconciliationReport;
import com.smartinventory.inventory.service.reservation.UnitPoolSkipLockedAllocator;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockReconciliationServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository transactionRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    private SimpleMeterRegistry meterRegistry;
    private StockReconciliationService reconciliationService;

    @BeforeEach
    void setUp() {
        meterRegistry = new SimpleMeterRegistry();
        reconciliationService = new StockReconciliationService(
                inventoryRepository,
                transactionRepository,
                reservationRepository,
                unitRepository,
                meterRegistry
        );
    }

    @Test
    void reconcileAll_healthyUnitPoolAndCounter_reportsZeroDrift() {
        InventoryItem poolItem = new InventoryItem("SKU-POOL", 10, 2, "WH-A");
        InventoryItem counterItem = new InventoryItem("SKU-CTR", 6, 2, "WH-B");
        counterItem.setReservedQuantity(4);

        when(inventoryRepository.findAll()).thenReturn(List.of(poolItem, counterItem));
        when(transactionRepository.summarizeLedgerBySku()).thenReturn(List.of(
                new Object[]{"SKU-POOL", 10L, 1L},
                new Object[]{"SKU-CTR", 10L, 1L}
        ));
        when(reservationRepository.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT))
                .thenReturn(List.of(
                        new Object[]{"SKU-POOL", UnitPoolSkipLockedAllocator.STRATEGY_NAME, 5L},
                        new Object[]{"SKU-CTR", "COUNTER", 4L}
                ));
        when(unitRepository.countAllUnitsBySkuAndStatus()).thenReturn(List.of(
                new Object[]{"SKU-POOL", InventoryReservationUnit.STATUS_AVAILABLE, 5L},
                new Object[]{"SKU-POOL", InventoryReservationUnit.STATUS_RESERVED, 5L}
        ));

        ReconciliationReport report = reconciliationService.reconcileAll();

        assertEquals("HEALTHY", report.status());
        assertEquals(2, report.totalSkusChecked());
        assertEquals(0, report.driftedSkus());
        assertEquals(0L, report.totalDriftUnits());
        assertTrue(report.drifts().isEmpty());
        assertEquals(0.0, meterRegistry.get(StockReconciliationService.METRIC_DRIFT_SKUS).gauge().value());
        assertEquals(0.0, meterRegistry.get(StockReconciliationService.METRIC_DRIFT_UNITS).gauge().value());
    }

    @Test
    void reconcileAll_detectsLedgerMismatchAndPoolOverflowAndUpdatesGauges() {
        InventoryItem brokenItem = new InventoryItem("SKU-BROKEN", 10, 2, "WH-A");

        when(inventoryRepository.findAll()).thenReturn(List.of(brokenItem));
        when(transactionRepository.summarizeLedgerBySku()).thenReturn(List.<Object[]>of(
                new Object[]{"SKU-BROKEN", 13L, 2L}
        ));
        when(reservationRepository.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT))
                .thenReturn(List.<Object[]>of(
                        new Object[]{"SKU-BROKEN", UnitPoolSkipLockedAllocator.STRATEGY_NAME, 5L}
                ));
        when(unitRepository.countAllUnitsBySkuAndStatus()).thenReturn(List.of(
                new Object[]{"SKU-BROKEN", InventoryReservationUnit.STATUS_AVAILABLE, 4L},
                new Object[]{"SKU-BROKEN", InventoryReservationUnit.STATUS_RESERVED, 7L}
        ));

        ReconciliationReport report = reconciliationService.reconcileAll();

        assertEquals("DRIFT_DETECTED", report.status());
        assertEquals(1, report.driftedSkus());
        assertTrue(report.totalDriftUnits() >= 6L);
        assertEquals(3, report.drifts().get(0).issues().size());
        assertEquals(1.0, meterRegistry.get(StockReconciliationService.METRIC_DRIFT_SKUS).gauge().value());
        assertEquals((double) report.totalDriftUnits(), meterRegistry.get(StockReconciliationService.METRIC_DRIFT_UNITS).gauge().value());
    }

    @Test
    void reconcileAll_ignoresDeletedItemWithHistoricalLedgerOnly() {
        when(inventoryRepository.findAll()).thenReturn(List.of());
        when(transactionRepository.summarizeLedgerBySku()).thenReturn(List.<Object[]>of(
                new Object[]{"SKU-DELETED", 50L, 2L}
        ));
        when(reservationRepository.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT))
                .thenReturn(List.of());
        when(unitRepository.countAllUnitsBySkuAndStatus()).thenReturn(List.of());

        ReconciliationReport report = reconciliationService.reconcileAll();

        assertEquals("HEALTHY", report.status());
        assertEquals(0, report.driftedSkus());
    }

    @Test
    void reconcileAll_detectsLegacyCounterDriftReadOnlyWithoutMutatingState() {
        InventoryItem counterItem = new InventoryItem("SKU-LEGACY-CTR", 8, 2, "WH-B");
        counterItem.setReservedQuantity(5);

        when(inventoryRepository.findAll()).thenReturn(List.of(counterItem));
        when(transactionRepository.summarizeLedgerBySku()).thenReturn(List.<Object[]>of(
                new Object[]{"SKU-LEGACY-CTR", 13L, 1L}
        ));
        when(reservationRepository.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT))
                .thenReturn(List.<Object[]>of(
                        new Object[]{"SKU-LEGACY-CTR", "COUNTER", 2L}
                ));
        when(unitRepository.countAllUnitsBySkuAndStatus()).thenReturn(List.of());

        ReconciliationReport report = reconciliationService.reconcileAll();

        assertEquals("DRIFT_DETECTED", report.status());
        assertEquals(1, report.driftedSkus());
        assertEquals(3L, report.totalDriftUnits());
        assertTrue(report.drifts().get(0).issues().get(0).contains("active COUNTER header total"));
        org.mockito.Mockito.verifyNoMoreInteractions(inventoryRepository);
    }
}
