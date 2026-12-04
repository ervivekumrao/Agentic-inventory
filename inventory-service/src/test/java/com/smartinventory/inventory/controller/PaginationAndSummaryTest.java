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

package com.smartinventory.inventory.controller;

import com.smartinventory.inventory.db.dialect.QueryDialect;
import com.smartinventory.inventory.dto.PagedResponse;
import com.smartinventory.inventory.importer.BulkDataImporter;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventorySummaryProjection;
import com.smartinventory.inventory.service.InventoryService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

class PaginationAndSummaryTest {

    private InventoryService inventoryService;
    private QueryDialect queryDialect;
    private BulkDataImporter bulkDataImporter;
    private InventoryRepository inventoryRepository;

    private InventoryController controller;

    @BeforeEach
    void setUp() {
        inventoryService = mock(InventoryService.class);
        queryDialect = mock(QueryDialect.class);
        bulkDataImporter = mock(BulkDataImporter.class);
        inventoryRepository = mock(InventoryRepository.class);

        controller = new InventoryController(
                inventoryService,
                queryDialect,
                bulkDataImporter,
                inventoryRepository,
                null
        );
    }

    @Test
    void testGetAllInventory_ClampsNegativePageAndExcessiveSize() {
        InventoryItem item = new InventoryItem("SKU-100", 20, 5, "W1");
        Page<InventoryItem> pageResult = new PageImpl<>(List.of(item));

        when(inventoryService.searchInventoryPaged(isNull(), isNull(), eq(false), any(Pageable.class))).thenReturn(pageResult);

        ResponseEntity<PagedResponse<InventoryItem>> response = controller.getAllInventory(null, null, false, null, -5, 500);

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(inventoryService).searchInventoryPaged(isNull(), isNull(), eq(false), pageableCaptor.capture());

        Pageable pageable = pageableCaptor.getValue();
        assertEquals(0, pageable.getPageNumber());
        assertEquals(200, pageable.getPageSize());
    }

    @Test
    void testGetInventorySummary_ReturnsValidShapeWithoutFakeValuationMultiplier() {
        InventorySummaryProjection summary = mock(InventorySummaryProjection.class);
        when(summary.getTotalSkus()).thenReturn(10L);
        when(summary.getTotalQuantity()).thenReturn(500L);
        when(summary.getLowStockCount()).thenReturn(2L);
        when(summary.getOutOfStockCount()).thenReturn(1L);
        when(summary.getOverstockedCount()).thenReturn(0L);

        when(inventoryRepository.getPortfolioSummaryProjection()).thenReturn(summary);
        when(inventoryRepository.getWarehouseSummaryProjections()).thenReturn(List.of());

        ResponseEntity<Map<String, Object>> response = controller.getInventorySummary();

        assertNotNull(response);
        assertEquals(200, response.getStatusCode().value());

        Map<String, Object> body = response.getBody();
        assertNotNull(body);
        assertEquals(10L, body.get("totalSkus"));
        assertEquals(500L, body.get("totalQuantity"));
        assertNull(body.get("totalValuation"));
    }

    @Test
    void testGetInventorySummary_JoinsCatalogCacheValuationAndMarksStaleWhenCatalogDown() {
        InventorySummaryProjection summary = mock(InventorySummaryProjection.class);
        when(summary.getTotalSkus()).thenReturn(2L);
        when(summary.getTotalQuantity()).thenReturn(15L);
        when(summary.getLowStockCount()).thenReturn(0L);
        when(summary.getOutOfStockCount()).thenReturn(0L);
        when(summary.getOverstockedCount()).thenReturn(0L);

        when(inventoryRepository.getPortfolioSummaryProjection()).thenReturn(summary);
        when(inventoryRepository.getWarehouseSummaryProjections()).thenReturn(List.of());
        when(inventoryRepository.findAll()).thenReturn(List.of(
                new InventoryItem("LAPTOP-1", 10, 2, "WH-1"),
                new InventoryItem("MOUSE-1", 5, 2, "WH-1")
        ));

        com.smartinventory.inventory.service.CatalogCacheService catalogCache =
                new com.smartinventory.inventory.service.CatalogCacheService();
        catalogCache.updateCache(List.of(
                Map.of("sku", "LAPTOP-1", "category", "Compute", "price", 1000.0),
                Map.of("sku", "MOUSE-1", "category", "Accessories", "price", 50.0)
        ));

        InventoryController catalogController = new InventoryController(
                inventoryService,
                queryDialect,
                bulkDataImporter,
                inventoryRepository,
                null,
                catalogCache,
                null,
                "http://localhost:8082"
        );

        ResponseEntity<Map<String, Object>> freshRes = catalogController.getInventorySummary();
        assertEquals(200, freshRes.getStatusCode().value());
        Map<String, Object> freshBody = freshRes.getBody();
        assertNotNull(freshBody);
        assertEquals(10250.0, (Double) freshBody.get("totalValuation"), 0.01);
        assertEquals(2, freshBody.get("pricedSkuCount"));
        assertEquals(false, freshBody.get("valuationStale"));
        assertFalse(((List<?>) freshBody.get("categoryValuation")).isEmpty());

        // Simulate expired TTL while catalog upstream is down (unreachable port) -> stale cache still returns valuation + stale flag
        com.smartinventory.inventory.service.CatalogCacheService spyCache = spy(catalogCache);
        doReturn(List.of(
                Map.of("sku", "LAPTOP-1", "category", "Compute", "price", 1000.0),
                Map.of("sku", "MOUSE-1", "category", "Accessories", "price", 50.0)
        )).when(spyCache).getCatalogList(any(), anyString());
        doReturn(false).when(spyCache).isCacheValid();

        InventoryController staleController = new InventoryController(
                inventoryService,
                queryDialect,
                bulkDataImporter,
                inventoryRepository,
                null,
                spyCache,
                null,
                "http://127.0.0.1:59999"
        );

        ResponseEntity<Map<String, Object>> staleRes = staleController.getInventorySummary();
        assertEquals(200, staleRes.getStatusCode().value());
        Map<String, Object> staleBody = staleRes.getBody();
        assertNotNull(staleBody);
        assertEquals(10250.0, (Double) staleBody.get("totalValuation"), 0.01);
        assertEquals(true, staleBody.get("valuationStale"));
    }
}
