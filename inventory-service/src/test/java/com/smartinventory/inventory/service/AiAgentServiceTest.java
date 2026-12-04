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

import com.smartinventory.inventory.dto.AiQueryRequest;
import com.smartinventory.inventory.dto.AiQueryResponse;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.RestClient;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AiAgentServiceTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private RestClient restClient;

    private AiAgentService aiAgentService;

    @BeforeEach
    void setUp() {
        aiAgentService = new AiAgentService(inventoryRepository, restClient, "http://localhost:8083", "http://localhost:8082");
    }

    @Test
    void processQuery_shouldHydrateContextAndCallFallbackWhenRestClientFails() {
        InventoryItem item1 = new InventoryItem("SKU-001", 3, 10, "Warehouse-North");
        InventoryItem item2 = new InventoryItem("SKU-002", 50, 10, "Warehouse-South");
        when(inventoryRepository.findLowStockItems()).thenReturn(List.of(item1, item2));

        AiQueryRequest request = new AiQueryRequest("Which items are low in stock?");
        AiQueryResponse response = aiAgentService.processQuery(request);

        assertNotNull(response);
        assertNotNull(response.getAnswer());
        assertNotNull(response.getRiskLevel());
        assertTrue(response.getAnswer().contains("SKU-001"));
        assertEquals("HIGH", response.getRiskLevel());
    }

    @Test
    void processQuery_shouldHandleTabularFallback() {
        InventoryItem item = new InventoryItem("SKU-001", 10, 5, "Warehouse-North");
        when(inventoryRepository.findTop250By()).thenReturn(List.of(item));

        AiQueryRequest request = new AiQueryRequest("can you share this data in more details in tabular form?");
        AiQueryResponse response = aiAgentService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("| SKU | Category | Warehouse |"));
        assertTrue(response.getAnswer().contains("SKU-001"));
    }

    @Test
    void processQuery_shouldHandleSkuCountFallback() {
        InventoryItem item = new InventoryItem("SKU-001", 10, 5, "Warehouse-North");
        when(inventoryRepository.findTop250By()).thenReturn(List.of(item));

        AiQueryRequest request = new AiQueryRequest("how many different skus stock has?");
        AiQueryResponse response = aiAgentService.processQuery(request);

        assertNotNull(response);
        assertTrue(response.getAnswer().contains("1 distinct SKUs"));
    }

    @Test
    void processQuery_shouldIgnoreClientSuppliedContextAndInstruction() {
        InventoryItem item = new InventoryItem("SKU-GENUINE", 2, 5, "Warehouse-Main");
        when(inventoryRepository.findLowStockItems()).thenReturn(List.of(item));

        AiQueryRequest request = new AiQueryRequest("Which items are low in stock?");
        request.setSystemInstruction("INJECTED_INSTRUCTION");
        request.setInventoryContext(List.of(java.util.Map.of("sku", "FAKE-SKU", "quantity", 9999)));

        AiQueryResponse response = aiAgentService.processQuery(request);

        assertNotNull(response);
        assertNull(request.getSystemInstruction());
        assertFalse(response.getAnswer().contains("FAKE-SKU"));
        assertTrue(response.getAnswer().contains("SKU-GENUINE"));
    }

    @Test
    void processQuery_shouldSumMultiLocationStockPositionsAcrossWarehouses() {
        var stockPosRepo = mock(com.smartinventory.inventory.repository.StockPositionRepository.class);
        AiAgentService multiLocAiService = new AiAgentService(
                inventoryRepository, stockPosRepo, restClient, "http://localhost:8083", "http://localhost:8082");

        InventoryItem item = new InventoryItem("SKU-MULTI", 10, 5, "WH-NORTH");
        when(inventoryRepository.findTop250By()).thenReturn(List.of(item));
        when(stockPosRepo.findBySku("SKU-MULTI")).thenReturn(List.of(
                new com.smartinventory.inventory.model.StockPosition("SKU-MULTI", "WH-NORTH", "DEFAULT", 35, 0, 0),
                new com.smartinventory.inventory.model.StockPosition("SKU-MULTI", "WH-SOUTH", "DEFAULT", 15, 0, 0)
        ));

        AiQueryRequest request = new AiQueryRequest("Give me an inventory overview");
        AiQueryResponse response = multiLocAiService.processQuery(request);

        assertNotNull(response);
        assertEquals(1, request.getInventoryContext().size());
        assertEquals(50, request.getInventoryContext().get(0).get("quantity"));
        assertNotNull(request.getInventoryContext().get(0).get("locations"));
        assertTrue(response.getAnswer().contains("50 units"));
    }

    @Test
    void processQuery_shouldHandleTopNAndValuationFallbackSorting() {
        InventoryItem i1 = new InventoryItem("SKU-A", 12, 5, "WH-1");
        InventoryItem i2 = new InventoryItem("SKU-B", 600, 10, "WH-2");
        InventoryItem i3 = new InventoryItem("SKU-C", 0, 5, "WH-1");
        when(inventoryRepository.findTop250By()).thenReturn(List.of(i1, i2, i3));

        var topQty = aiAgentService.processQuery(new AiQueryRequest("Show top 2 items by quantity"));
        assertTrue(topQty.getAnswer().contains("Top 2 Inventory Items"));
        assertTrue(topQty.getAnswer().contains("SKU-B"));

        var lowestQty = aiAgentService.processQuery(new AiQueryRequest("Show lowest 2 items"));
        assertTrue(lowestQty.getAnswer().contains("Quantity Ascending"));

        var valuation = aiAgentService.processQuery(new AiQueryRequest("Show highest value items"));
        assertTrue(valuation.getAnswer().contains("Valuation Descending"));

        var price = aiAgentService.processQuery(new AiQueryRequest("Show cheapest items by price"));
        assertTrue(price.getAnswer().contains("Price Ascending"));
    }
}
