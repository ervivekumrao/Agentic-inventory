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
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.service.InventoryService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.springframework.context.annotation.Import;
import com.smartinventory.inventory.config.SecurityConfig;

@WebMvcTest(InventoryController.class)
@Import(SecurityConfig.class)
class InventoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private InventoryService inventoryService;

    @MockitoBean
    private QueryDialect queryDialect;

    @MockitoBean
    private com.smartinventory.inventory.importer.BulkDataImporter bulkDataImporter;

    @MockitoBean
    private com.smartinventory.inventory.repository.InventoryRepository inventoryRepository;

    @Test
    @WithMockUser
    void getAllInventory_shouldReturnList() throws Exception {
        InventoryItem item = new InventoryItem("SKU-001", 100, 10, "WH-1");
        item.setId(1L);
        org.springframework.data.domain.Page<InventoryItem> paged = new org.springframework.data.domain.PageImpl<>(List.of(item));
        when(inventoryService.searchInventoryPaged(eq("SKU"), eq("WH-1"), eq(true), any(org.springframework.data.domain.Pageable.class))).thenReturn(paged);

        mockMvc.perform(get("/api/inventory?q=SKU&location=WH-1&lowStock=true&sort=quantity,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].sku").value("SKU-001"));
    }

    @Test
    @WithMockUser(username = "manager", roles = {"MANAGER"})
    void updateInventoryItem_shouldReturnUpdated() throws Exception {
        InventoryItem item = new InventoryItem("SKU-001", 100, 15, "WH-NEW");
        item.setId(1L);
        when(inventoryService.updateInventoryItem(eq("SKU-001"), eq(15), eq("WH-NEW"))).thenReturn(item);

        Map<String, Object> req = Map.of(
                "reorderThreshold", 15,
                "warehouseLocation", "WH-NEW"
        );

        mockMvc.perform(put("/api/inventory/SKU-001")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reorderThreshold").value(15))
                .andExpect(jsonPath("$.warehouseLocation").value("WH-NEW"));
    }

    @Test
    @WithMockUser(username = "viewer", roles = {"USER"})
    void updateInventoryItem_shouldReturnForbidden_forUserRole() throws Exception {
        Map<String, Object> req = Map.of(
                "reorderThreshold", 15,
                "warehouseLocation", "WH-NEW"
        );

        mockMvc.perform(put("/api/inventory/SKU-001")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void updateInventoryItem_shouldReturnConflict_onOptimisticLockFailure() throws Exception {
        when(inventoryService.updateInventoryItem(eq("SKU-001"), eq(15), eq("WH-NEW")))
                .thenThrow(new org.springframework.orm.ObjectOptimisticLockingFailureException(InventoryItem.class, "SKU-001"));

        Map<String, Object> req = Map.of(
                "reorderThreshold", 15,
                "warehouseLocation", "WH-NEW"
        );

        mockMvc.perform(put("/api/inventory/SKU-001")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("The inventory item was modified concurrently by another transaction. Please retry."));
    }

    @Test
    @WithMockUser
    void getInventoryBySku_shouldReturnItem_whenExists() throws Exception {
        InventoryItem item = new InventoryItem("SKU-001", 100, 10, "WH-1");
        item.setId(1L);
        when(inventoryService.getInventoryBySku("SKU-001")).thenReturn(Optional.of(item));

        mockMvc.perform(get("/api/inventory/SKU-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("SKU-001"));
    }

    @Test
    @WithMockUser
    void getInventoryBySku_shouldReturnNotFound_whenNotExists() throws Exception {
        when(inventoryService.getInventoryBySku("UNKNOWN")).thenReturn(Optional.empty());

        mockMvc.perform(get("/api/inventory/UNKNOWN"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void createInventoryItem_shouldReturnCreated() throws Exception {
        InventoryItem item = new InventoryItem("SKU-002", 50, 5, "WH-2");
        item.setId(2L);
        when(inventoryService.createInventoryItem(any(InventoryItem.class))).thenReturn(item);

        mockMvc.perform(post("/api/inventory")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(item)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("SKU-002"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void adjustStock_shouldReturnUpdated() throws Exception {
        InventoryItem item = new InventoryItem("SKU-001", 60, 10, "WH-1");
        item.setId(1L);
        when(inventoryService.adjustStock(eq("SKU-001"), eq(10), any(String.class), any(String.class))).thenReturn(item);

        Map<String, Object> req = Map.of(
                "quantityChange", 10,
                "transactionType", "IN",
                "referenceId", "PO-99"
        );

        mockMvc.perform(post("/api/inventory/SKU-001/adjust")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(60));
    }

    @Test
    @WithMockUser
    void getTransactions_shouldReturnList() throws Exception {
        StockTransaction tx = new StockTransaction("SKU-001", 10, "IN", "PO-99");
        when(inventoryService.getTransactionsForSku("SKU-001")).thenReturn(List.of(tx));

        mockMvc.perform(get("/api/inventory/SKU-001/transactions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].referenceId").value("PO-99"));
    }

    @Test
    @WithMockUser
    void getDatabaseInfo_shouldReturnMetadata() throws Exception {
        when(queryDialect.getDatabaseMetadata()).thenReturn(Map.of("databaseType", "POSTGRESQL"));

        mockMvc.perform(get("/api/inventory/database-info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.databaseType").value("POSTGRESQL"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void importInventoryCsvText_shouldReturnBulkImportResult() throws Exception {
        com.smartinventory.inventory.dto.BulkImportResult result = new com.smartinventory.inventory.dto.BulkImportResult(true, 1, 1, 0, 10, "Success");
        when(bulkDataImporter.importFromCsvContent(any(String.class))).thenReturn(result);

        mockMvc.perform(post("/api/inventory/import/csv")
                .with(csrf())
                .contentType(MediaType.TEXT_PLAIN)
                .content("sku,quantity,reorder_threshold,warehouse_location\nTEST-01,10,5,WH-1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.importedRecords").value(1));
    }
}
