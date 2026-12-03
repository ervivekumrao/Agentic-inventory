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
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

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
        when(inventoryRepository.findBySku("SKU-001")).thenReturn(Optional.of(item));
        when(inventoryRepository.save(any(InventoryItem.class))).thenReturn(item);

        InventoryItem updated = inventoryService.adjustStock("SKU-001", 10, "IN", "PO-123");
        assertEquals(60, updated.getQuantity());
        verify(transactionRepository, times(1)).save(any(StockTransaction.class));
        verify(outboxEventRepository, times(1)).save(any(com.smartinventory.inventory.model.OutboxEvent.class));
    }

    @Test
    void adjustStock_shouldThrowException_whenInsufficientStock() {
        when(inventoryRepository.findBySku("SKU-001")).thenReturn(Optional.of(item));

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-001", -100, "OUT", "ORDER-1"));
    }

    @Test
    void adjustStock_shouldThrowException_whenReducingBelowReservedUnits() {
        when(inventoryRepository.findBySku("SKU-001")).thenReturn(Optional.of(item));
        when(unitRepository.countBySkuAndStatus("SKU-001", "RESERVED")).thenReturn(45L);

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("SKU-001", -10, "ADJUSTMENT", "AUDIT"));
    }

    @Test
    void adjustStock_shouldThrowException_whenItemNotFound() {
        when(inventoryRepository.findBySku("UNKNOWN")).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> inventoryService.adjustStock("UNKNOWN", 10, "IN", "PO-1"));
    }

    @Test
    void deleteInventoryItem_shouldDeleteAndPublish_whenExists() {
        when(inventoryRepository.existsBySku("SKU-001")).thenReturn(true);

        inventoryService.deleteInventoryItem("SKU-001");

        verify(unitRepository, times(1)).deleteBySku("SKU-001");
        verify(inventoryRepository, times(1)).deleteBySku("SKU-001");
        verify(transactionRepository, times(1)).save(any(StockTransaction.class));
        verify(outboxEventRepository, times(1)).save(any(com.smartinventory.inventory.model.OutboxEvent.class));
    }

    @Test
    void deleteInventoryItem_shouldThrowException_whenNotFound() {
        when(inventoryRepository.existsBySku("UNKNOWN")).thenReturn(false);

        assertThrows(IllegalArgumentException.class, () -> inventoryService.deleteInventoryItem("UNKNOWN"));
    }

    @Test
    void getTransactionsForSku_shouldReturnList() {
        StockTransaction tx = new StockTransaction("SKU-001", 50, "INITIAL", "SETUP");
        when(transactionRepository.findBySku("SKU-001")).thenReturn(List.of(tx));

        List<StockTransaction> txs = inventoryService.getTransactionsForSku("SKU-001");
        assertEquals(1, txs.size());
    }
}
