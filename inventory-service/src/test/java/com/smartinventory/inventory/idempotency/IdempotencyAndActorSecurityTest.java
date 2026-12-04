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

package com.smartinventory.inventory.idempotency;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.IdempotencyKeyRepository;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:idempotency_test_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class IdempotencyAndActorSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private StockTransactionRepository transactionRepository;

    @Autowired
    private PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private IdempotencyKeyRepository idempotencyKeyRepository;

    private String managerBearerToken;

    @BeforeEach
    void setUp() throws Exception {
        idempotencyKeyRepository.deleteAll();
        transactionRepository.deleteAll();
        purchaseOrderRepository.deleteAll();
        inventoryRepository.deleteAll();

        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"manager\",\"password\":\"manager123\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        managerBearerToken = loginJson.get("accessToken").asText();
    }

    @Test
    void createAndAdjustWithSameIdempotencyKey_writesSingleLedgerRowWithJwtActor_andRejectsBodyConflictWith422() throws Exception {
        String createBody = """
                {"sku":"IDEMP-SKU-1","quantity":20,"reorderThreshold":5,"warehouseLocation":"WH-IDEMP"}
                """;

        MvcResult firstCreate = mockMvc.perform(post("/api/inventory")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "create-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("IDEMP-SKU-1"))
                .andReturn();

        MvcResult replayCreate = mockMvc.perform(post("/api/inventory")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "create-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andReturn();

        assertThat(replayCreate.getResponse().getContentAsString())
                .isEqualTo(firstCreate.getResponse().getContentAsString());

        // Same key with different payload must return 422 Unprocessable Entity
        String differentCreateBody = """
                {"sku":"IDEMP-SKU-2","quantity":99,"reorderThreshold":5,"warehouseLocation":"WH-IDEMP"}
                """;
        mockMvc.perform(post("/api/inventory")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "create-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(differentCreateBody))
                .andExpect(status().isUnprocessableEntity());

        // Adjust twice with same key
        String adjustBody = """
                {"quantityChange":5,"transactionType":"ADJUSTMENT","referenceId":"CYCLE-1"}
                """;
        mockMvc.perform(post("/api/inventory/IDEMP-SKU-1/adjust")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "adjust-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(25));

        mockMvc.perform(post("/api/inventory/IDEMP-SKU-1/adjust")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "adjust-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustBody))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotency-Replayed", "true"))
                .andExpect(jsonPath("$.quantity").value(25));

        // Same adjust key with different body yields 422
        mockMvc.perform(post("/api/inventory/IDEMP-SKU-1/adjust")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "adjust-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\":99,\"transactionType\":\"ADJUSTMENT\",\"referenceId\":\"CYCLE-2\"}"))
                .andExpect(status().isUnprocessableEntity());

        List<StockTransaction> txs = transactionRepository.findBySku("IDEMP-SKU-1");
        assertThat(txs).hasSize(2);
        assertThat(txs.get(0).getTransactionType()).isEqualTo("INITIAL");
        assertThat(txs.get(0).getCreatedBy()).isEqualTo("manager");
        assertThat(txs.get(0).getSource()).isEqualTo("API");
        assertThat(txs.get(1).getTransactionType()).isEqualTo("ADJUSTMENT");
        assertThat(txs.get(1).getQuantityChange()).isEqualTo(5);
        assertThat(txs.get(1).getCreatedBy()).isEqualTo("manager");
        assertThat(txs.get(1).getSource()).isEqualTo("API");
    }

    @Test
    void bulkAndPurchaseOrder_supportIdempotencyReplayAndConflict() throws Exception {
        String bulkBody = """
                [{"sku":"BULK-IDEMP-1","quantity":12,"reorderThreshold":3,"warehouseLocation":"WH-B"}]
                """;
        mockMvc.perform(post("/api/inventory/bulk")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "bulk-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bulkBody))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/inventory/bulk")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "bulk-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(bulkBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Replayed", "true"));

        List<StockTransaction> bulkTxs = transactionRepository.findBySku("BULK-IDEMP-1");
        assertThat(bulkTxs).hasSize(1);
        assertThat(bulkTxs.get(0).getCreatedBy()).isEqualTo("manager");
        assertThat(bulkTxs.get(0).getSource()).isEqualTo("BULK_API");

        String poBody = """
                {"orderNumber":"PO-IDEMP-100","supplierCode":"SUP-01","items":[{"sku":"BULK-IDEMP-1","orderedQuantity":10,"unitCost":25.5}]}
                """;
        mockMvc.perform(post("/api/inventory/po")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "po-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(poBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value("PO-IDEMP-100"));

        mockMvc.perform(post("/api/inventory/po")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "po-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(poBody))
                .andExpect(status().isCreated())
                .andExpect(header().string("Idempotency-Replayed", "true"));

        mockMvc.perform(post("/api/inventory/po")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "po-key-001")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"orderNumber\":\"PO-IDEMP-101\",\"supplierCode\":\"SUP-01\",\"items\":[{\"sku\":\"BULK-IDEMP-1\",\"orderedQuantity\":5,\"unitCost\":10.0}]}"))
                .andExpect(status().isUnprocessableEntity());
    }
}
