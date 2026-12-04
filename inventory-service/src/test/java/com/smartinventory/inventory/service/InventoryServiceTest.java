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

import com.smartinventory.inventory.kafka.StockUpdateEvent;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository transactionRepository;

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @Mock
    private PurchaseOrderRepository purchaseOrderRepository;

    @Mock
    private com.smartinventory.inventory.repository.StockPositionRepository stockPositionRepository;

    @InjectMocks
    private InventoryService inventoryService;

    private InventoryItem item;

    @BeforeEach
    void setUp() {
        item = new InventoryItem("SKU-001", 50, 10, "Warehouse-A");
        item.setId(1L);
    }

    @Test
    void getAllInventory_shouldReturnList() {
        when(inventoryRepository.findAll()).thenReturn(List.of(item));
        List<InventoryItem> items = inventoryService.getAllInventory();
        assertEquals(1, items.size());
    }

    @Test
    void getInventoryBySku_shouldReturnItem_whenExists() {
        when(inventoryRepository.findBySku("SKU-001")).thenReturn(Optional.of(item));
        Optional<InventoryItem> found = inventoryService.getInventoryBySku("SKU-001");
        assertTrue(found.isPresent());
        assertEquals(50, found.get().getQuantity());
    }

    @Test
    void getLowStockItems_shouldReturnFilteredList() {
        InventoryItem lowItem = new InventoryItem("SKU-002", 5, 10, "Warehouse-A");
        when(inventoryRepository.findLowStockItems()).thenReturn(List.of(lowItem));

        List<InventoryItem> lowStock = inventoryService.getLowStockItems();
        assertEquals(1, lowStock.size());
        assertEquals("SKU-002", lowStock.get(0).getSku());
    }

    @Test
    void createInventoryItem_shouldSaveAndPublish_whenNotExists() {
        when(inventoryRepository.existsBySku("SKU-001")).thenReturn(false);
        when(inventoryRepository.save(any(InventoryItem.class))).thenReturn(item);

        InventoryItem created = inventoryService.createInventoryItem(item);
        assertNotNull(created);
        verify(transactionRepository, times(1)).save(any(StockTransaction.class));
        verify(outboxEventRepository, times(1)).save(any(com.smartinventory.inventory.model.OutboxEvent.class));
    }

    @Test
    void createInventoryItem_shouldThrowException_whenExists() {
        when(inventoryRepository.existsBySku("SKU-001")).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> inventoryService.createInventoryItem(item));
    }

    @Test
    void adjustStock_shouldUpdate_whenValid() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(inventoryRepository.save(any(InventoryItem.class))).thenReturn(item);

        InventoryItem updated = inventoryService.adjustStock("SKU-001", 10, "IN", "PO-123");
        assertEquals(60, updated.getQuantity());
        verify(transactionRepository, times(1)).save(any(StockTransaction.class));
        verify(outboxEventRepository, times(1)).save(any(com.smartinventory.inventory.model.OutboxEvent.class));
    }

    @Test
    void adjustStock_shouldThrowException_whenInsufficientStock() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-001", -100, "OUT", "ORDER-1"));
    }

    @Test
    void adjustStock_shouldThrowException_whenReducingBelowReservedUnits() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(unitRepository.countBySkuAndStatus("SKU-001", "RESERVED")).thenReturn(45L);

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-001", -10, "ADJUSTMENT", "AUDIT"));
    }

    @Test
    void adjustStock_shouldRejectMinusEightWhenFiveOfTenReservedInUnitPool() {
        InventoryItem tenItem = new InventoryItem("SKU-010", 10, 2, "WH-A");
        when(inventoryRepository.findBySkuForUpdate("SKU-010")).thenReturn(Optional.of(tenItem));
        when(unitRepository.countBySkuAndStatus("SKU-010", "RESERVED")).thenReturn(5L);

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-010", -8, "ADJUSTMENT", "AUDIT"));
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void adjustStock_shouldAllowValidReductionAboveUnitPoolReservedAndTrimSurplus() {
        InventoryItem tenItem = new InventoryItem("SKU-010", 10, 2, "WH-A");
        when(inventoryRepository.findBySkuForUpdate("SKU-010")).thenReturn(Optional.of(tenItem));
        when(inventoryRepository.save(any(InventoryItem.class))).thenReturn(tenItem);
        when(unitRepository.countBySkuAndStatus("SKU-010", "RESERVED")).thenReturn(5L);
        when(unitRepository.countBySkuAndStatus("SKU-010", "AVAILABLE")).thenReturn(0L);

        InventoryItem updated = inventoryService.adjustStock("SKU-010", -2, "ADJUSTMENT", "AUDIT");
        assertEquals(8, updated.getQuantity());
    }

    @Test
    void adjustStock_counterModeShouldAllowReducingFreeQuantityWithoutDoubleCountingReservedQuantity() {
        InventoryItem counterItem = new InventoryItem("SKU-CNT", 5, 2, "WH-A");
        counterItem.setReservedQuantity(5);
        when(inventoryRepository.findBySkuForUpdate("SKU-CNT")).thenReturn(Optional.of(counterItem));
        when(inventoryRepository.save(any(InventoryItem.class))).thenReturn(counterItem);
        when(unitRepository.countBySkuAndStatus("SKU-CNT", "RESERVED")).thenReturn(0L);
        when(unitRepository.countBySkuAndStatus("SKU-CNT", "AVAILABLE")).thenReturn(0L);

        InventoryItem updated = inventoryService.adjustStock("SKU-CNT", -2, "ADJUSTMENT", "AUDIT");
        assertEquals(3, updated.getQuantity());
        assertEquals(5, updated.getReservedQuantity());

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-CNT", -4, "ADJUSTMENT", "AUDIT"));
    }

    @Test
    void adjustStock_shouldThrowException_whenItemNotFound() {
        when(inventoryRepository.findBySkuForUpdate("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("UNKNOWN", 10, "IN", "PO-1"));
    }

    @Test
    void adjustStock_shouldRejectUnsupportedTransactionType() {
        assertThrows(IllegalArgumentException.class,
                () -> inventoryService.adjustStock("SKU-001", 5, "ARBITRARY_CUSTOM_TYPE", "REF-1"));
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void applyImportItem_unchangedQuantityAndMetadataWritesZeroLedgerRows() {
        InventoryItem existing = new InventoryItem("SKU-001", 50, 10, "Warehouse-A");
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(existing));

        inventoryService.applyImportItem(new InventoryItem("SKU-001", 50, 10, "Warehouse-A"), "CSV_IMPORT");

        verify(transactionRepository, never()).save(any());
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void applyImportItem_changedQuantityWritesImportAdjustmentDelta() {
        InventoryItem existing = new InventoryItem("SKU-001", 50, 10, "Warehouse-A");
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(existing));
        when(inventoryRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));
        when(unitRepository.countBySkuAndStatus("SKU-001", "RESERVED")).thenReturn(0L);

        inventoryService.applyImportItem(new InventoryItem("SKU-001", 65, 10, "Warehouse-A"), "CSV_IMPORT");

        org.mockito.ArgumentCaptor<StockTransaction> txCaptor = org.mockito.ArgumentCaptor.forClass(StockTransaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        assertEquals(15, txCaptor.getValue().getQuantityChange());
        assertEquals("IMPORT_ADJUSTMENT", txCaptor.getValue().getTransactionType());
    }

    @Test
    void deleteInventoryItem_shouldSoftDeleteAndPublish_whenNoBlockersExist() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(reservationRepository.countBySkuAndStatus("SKU-001", "PENDING_PAYMENT")).thenReturn(0L);
        when(unitRepository.countBySkuAndStatus("SKU-001", "RESERVED")).thenReturn(0L);
        when(purchaseOrderRepository.countOpenPoLinesForSku(eq("SKU-001"), anyList())).thenReturn(0L);
        when(inventoryRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));

        inventoryService.deleteInventoryItem("SKU-001");

        assertNotNull(item.getDeletedAt());
        assertEquals(0, item.getQuantity());
        verify(inventoryRepository, never()).deleteBySku("SKU-001");
        verify(inventoryRepository, times(1)).save(item);
        verify(unitRepository, times(1)).deleteBySku("SKU-001");
        org.mockito.ArgumentCaptor<StockTransaction> txCaptor = org.mockito.ArgumentCaptor.forClass(StockTransaction.class);
        verify(transactionRepository, times(1)).save(txCaptor.capture());
        assertEquals(-50, txCaptor.getValue().getQuantityChange());
        assertEquals("DELETED", txCaptor.getValue().getTransactionType());
        verify(outboxEventRepository, times(1)).save(any(com.smartinventory.inventory.model.OutboxEvent.class));
    }

    @Test
    void deleteInventoryItem_shouldBlockWhenActiveReservationsExist() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(reservationRepository.countBySkuAndStatus("SKU-001", "PENDING_PAYMENT")).thenReturn(1L);

        assertThrows(IllegalStateException.class, () -> inventoryService.deleteInventoryItem("SKU-001"));
        assertNull(item.getDeletedAt());
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void deleteInventoryItem_shouldBlockWhenOpenPurchaseOrderLinesExist() {
        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(reservationRepository.countBySkuAndStatus("SKU-001", "PENDING_PAYMENT")).thenReturn(0L);
        when(unitRepository.countBySkuAndStatus("SKU-001", "RESERVED")).thenReturn(0L);
        when(purchaseOrderRepository.countOpenPoLinesForSku(eq("SKU-001"), anyList())).thenReturn(2L);

        assertThrows(IllegalStateException.class, () -> inventoryService.deleteInventoryItem("SKU-001"));
        assertNull(item.getDeletedAt());
        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void createInventoryItem_shouldRestoreSoftDeletedSku() {
        InventoryItem deleted = new InventoryItem("SKU-001", 0, 10, "WH-OLD");
        deleted.setId(42L);
        deleted.setDeletedAt(Instant.now().minusSeconds(60));
        when(inventoryRepository.existsBySku("SKU-001")).thenReturn(false);
        when(inventoryRepository.findBySkuIncludingDeleted("SKU-001")).thenReturn(Optional.of(deleted));
        when(inventoryRepository.save(any(InventoryItem.class))).thenAnswer(inv -> inv.getArgument(0));

        InventoryItem restored = inventoryService.createInventoryItem(new InventoryItem("SKU-001", 25, 5, "WH-NEW"));

        assertNull(restored.getDeletedAt());
        assertEquals(42L, restored.getId());
        assertEquals(25, restored.getQuantity());
        assertEquals(5, restored.getReorderThreshold());
        assertEquals("WH-NEW", restored.getWarehouseLocation());
    }

    @Test
    void deleteInventoryItem_shouldThrowException_whenNotFound() {
        when(inventoryRepository.findBySkuForUpdate("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> inventoryService.deleteInventoryItem("UNKNOWN"));
    }

    @Test
    void getTransactionsForSku_shouldReturnList() {
        StockTransaction tx = new StockTransaction("SKU-001", 50, "INITIAL", "SETUP");
        when(transactionRepository.findBySku("SKU-001")).thenReturn(List.of(tx));

        List<StockTransaction> txs = inventoryService.getTransactionsForSku("SKU-001");
        assertEquals(1, txs.size());
    }

    @Test
    void transferStock_movesStockBetweenLocationsAndWritesPairedLedgerRows() {
        com.smartinventory.inventory.model.StockPosition fromPos =
                new com.smartinventory.inventory.model.StockPosition("SKU-001", "WH-A", "DEFAULT", 50, 5, 0);
        com.smartinventory.inventory.model.StockPosition toPos =
                new com.smartinventory.inventory.model.StockPosition("SKU-001", "WH-B", "DEFAULT", 10, 0, 0);

        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate("SKU-001", "WH-A", "DEFAULT"))
                .thenReturn(Optional.of(fromPos));
        when(stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate("SKU-001", "WH-B", "DEFAULT"))
                .thenReturn(Optional.of(toPos));
        when(stockPositionRepository.save(any(com.smartinventory.inventory.model.StockPosition.class)))
                .thenAnswer(inv -> inv.getArgument(0));

        var req = new com.smartinventory.inventory.dto.StockTransferRequest(
                "SKU-001", "WH-A", "WH-B", 20, "DEFAULT", "XFER-2026");
        var res = inventoryService.transferStock(req);

        assertEquals(20, res.transferredQuantity());
        assertEquals(30, res.fromRemainingQuantity());
        assertEquals(30, res.toNewQuantity());
        assertEquals(50, res.totalItemQuantity());
        assertEquals("XFER-2026", res.referenceId());

        org.mockito.ArgumentCaptor<StockTransaction> txCaptor = org.mockito.ArgumentCaptor.forClass(StockTransaction.class);
        verify(transactionRepository, times(2)).save(txCaptor.capture());
        List<StockTransaction> txs = txCaptor.getAllValues();
        assertEquals("TRANSFER_OUT", txs.get(0).getTransactionType());
        assertEquals(-20, txs.get(0).getQuantityChange());
        assertEquals("TRANSFER_IN", txs.get(1).getTransactionType());
        assertEquals(20, txs.get(1).getQuantityChange());
        assertEquals(txs.get(0).getReferenceId(), txs.get(1).getReferenceId());
    }

    @Test
    void transferStock_rejectsInsufficientAvailableStockAtSource() {
        com.smartinventory.inventory.model.StockPosition fromPos =
                new com.smartinventory.inventory.model.StockPosition("SKU-001", "WH-A", "DEFAULT", 10, 5, 0);

        when(inventoryRepository.findBySkuForUpdate("SKU-001")).thenReturn(Optional.of(item));
        when(stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate("SKU-001", "WH-A", "DEFAULT"))
                .thenReturn(Optional.of(fromPos));
        when(stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate("SKU-001", "WH-B", "DEFAULT"))
                .thenReturn(Optional.empty());

        var req = new com.smartinventory.inventory.dto.StockTransferRequest(
                "SKU-001", "WH-A", "WH-B", 8, "DEFAULT", "XFER-FAIL");
        assertThrows(IllegalArgumentException.class, () -> inventoryService.transferStock(req));
        verify(transactionRepository, never()).save(any());
    }

    @Test
    void transferStock_rejectsSameSourceAndDestination() {
        var req = new com.smartinventory.inventory.dto.StockTransferRequest(
                "SKU-001", "WH-A", "WH-A", 5, "DEFAULT", "XFER-SAME");
        assertThrows(IllegalArgumentException.class, () -> inventoryService.transferStock(req));
        verify(inventoryRepository, never()).findBySkuForUpdate(any());
    }
}
