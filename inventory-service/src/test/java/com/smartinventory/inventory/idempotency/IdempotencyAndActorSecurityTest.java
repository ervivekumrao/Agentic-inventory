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
import com.smartinventory.inventory.model.IdempotencyKeyId;
import com.smartinventory.inventory.model.IdempotencyKeyRecord;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.IdempotencyKeyRepository;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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

    @Autowired
    private IdempotencyService idempotencyService;

    private String managerBearerToken;
    private String operatorBearerToken;

    @BeforeEach
    void setUp() throws Exception {
        idempotencyKeyRepository.deleteAll();
        transactionRepository.deleteAll();
        purchaseOrderRepository.deleteAll();
        inventoryRepository.deleteAll();

        managerBearerToken = login("manager", "manager123");
        operatorBearerToken = login("operator", "operator123");
    }

    private String login(String username, String password) throws Exception {
        MvcResult loginRes = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode loginJson = objectMapper.readTree(loginRes.getResponse().getContentAsString());
        return loginJson.get("accessToken").asText();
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
    void differentUsersUsingSameIdempotencyKey_areIsolatedAndDoNotLeakResponses() throws Exception {
        String managerBody = """
                {"sku":"SCOPE-SKU-A","quantity":10,"reorderThreshold":2,"warehouseLocation":"WH-A"}
                """;
        String operatorBody = """
                {"sku":"SCOPE-SKU-B","quantity":30,"reorderThreshold":4,"warehouseLocation":"WH-B"}
                """;

        mockMvc.perform(post("/api/v1/inventory")
                        .header("Authorization", "Bearer " + managerBearerToken)
                        .header("Idempotency-Key", "order-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(managerBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("SCOPE-SKU-A"));

        // Operator using the exact same key 'order-1' must execute independently, not get manager's response or 422
        mockMvc.perform(post("/api/v1/inventory")
                        .header("Authorization", "Bearer " + operatorBearerToken)
                        .header("Idempotency-Key", "order-1")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(operatorBody))
                .andExpect(status().isCreated())
                .andExpect(header().doesNotExist("Idempotency-Replayed"))
                .andExpect(jsonPath("$.sku").value("SCOPE-SKU-B"));

        assertThat(idempotencyKeyRepository.findById(new IdempotencyKeyId("manager", "order-1"))).isPresent();
        assertThat(idempotencyKeyRepository.findById(new IdempotencyKeyId("operator", "order-1"))).isPresent();
    }

    @Test
    void twentySimultaneousIdenticalRequests_changeStockExactlyOnce() throws Exception {
        inventoryRepository.save(new InventoryItem("CONCURRENT-SKU-1", 100, 10, "WH-CONC"));

        String adjustBody = """
                {"quantityChange":5,"transactionType":"ADJUSTMENT","referenceId":"BURST-1"}
                """;

        int threads = 20;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Integer>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            Callable<Integer> task = () -> {
                ready.countDown();
                start.await();
                MvcResult res = mockMvc.perform(post("/api/v1/inventory/CONCURRENT-SKU-1/adjust")
                                .header("Authorization", "Bearer " + managerBearerToken)
                                .header("Idempotency-Key", "concurrent-burst-key")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(adjustBody))
                        .andReturn();
                int st = res.getResponse().getStatus();
                if (st == 409) {
                    assertThat(res.getResponse().getHeader("Retry-After")).isEqualTo("1");
                }
                return st;
            };
            futures.add(pool.submit(task));
        }

        ready.await();
        start.countDown();

        List<Integer> statuses = new ArrayList<>();
        for (Future<Integer> f : futures) {
            statuses.add(f.get());
        }
        pool.shutdown();

        assertThat(statuses).allSatisfy(s -> assertThat(s).isIn(200, 409));
        assertThat(statuses).contains(200);

        InventoryItem updated = inventoryRepository.findBySku("CONCURRENT-SKU-1").orElseThrow();
        assertThat(updated.getQuantity()).isEqualTo(105);
        assertThat(transactionRepository.findBySku("CONCURRENT-SKU-1")).hasSize(1);
    }

    @Test
    void failed5xxRequest_releasesInProgressKeySoClientCanRetry_andOversizedBodyIsCapped() throws Exception {
        IdempotencyFilter filter = new IdempotencyFilter(idempotencyService);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("manager", "n/a", List.of()));
        try {
            // 1. Failing 500 request must delete IN_PROGRESS row
            MockHttpServletRequest req500 = new MockHttpServletRequest("POST", "/api/v1/inventory/SKU-500/adjust");
            req500.addHeader("Idempotency-Key", "retry-after-500");
            req500.setContent("{\"quantityChange\":1}".getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse res500 = new MockHttpServletResponse();

            FilterChain failingChain = (req, res) -> ((jakarta.servlet.http.HttpServletResponse) res).setStatus(500);
            filter.doFilter(req500, res500, failingChain);

            assertThat(res500.getStatus()).isEqualTo(500);
            assertThat(idempotencyKeyRepository.findById(new IdempotencyKeyId("manager", "retry-after-500"))).isEmpty();

            // 2. Retry succeeds with oversized > 8192 body -> capped at <= 8192 and replays cleanly
            String hugeBody = "{\"data\":\"" + "x".repeat(9000) + "\"}";
            MockHttpServletRequest reqOk = new MockHttpServletRequest("POST", "/api/v1/inventory/SKU-500/adjust");
            reqOk.addHeader("Idempotency-Key", "retry-after-500");
            reqOk.setContent("{\"quantityChange\":1}".getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse resOk = new MockHttpServletResponse();

            FilterChain okChain = (req, res) -> {
                jakarta.servlet.http.HttpServletResponse httpRes = (jakarta.servlet.http.HttpServletResponse) res;
                httpRes.setStatus(200);
                httpRes.setContentType(MediaType.APPLICATION_JSON_VALUE);
                httpRes.getWriter().write(hugeBody);
            };
            filter.doFilter(reqOk, resOk, okChain);
            assertThat(resOk.getStatus()).isEqualTo(200);

            IdempotencyKeyRecord saved = idempotencyKeyRepository
                    .findById(new IdempotencyKeyId("manager", "retry-after-500"))
                    .orElseThrow();
            assertThat(saved.getStatus()).isEqualTo(IdempotencyKeyRecord.STATUS_COMPLETED);
            assertThat(saved.getResponseBody().length()).isLessThanOrEqualTo(IdempotencyService.MAX_STORED_BODY_LENGTH);
            assertThat(saved.getResponseBody()).contains("idempotentReplay");

            MockHttpServletRequest reqReplay = new MockHttpServletRequest("POST", "/api/v1/inventory/SKU-500/adjust");
            reqReplay.addHeader("Idempotency-Key", "retry-after-500");
            reqReplay.setContent("{\"quantityChange\":1}".getBytes(StandardCharsets.UTF_8));
            MockHttpServletResponse resReplay = new MockHttpServletResponse();
            filter.doFilter(reqReplay, resReplay, okChain);

            assertThat(resReplay.getStatus()).isEqualTo(200);
            assertThat(resReplay.getHeader("Idempotency-Replayed")).isEqualTo("true");
            assertThat(resReplay.getContentAsString()).contains("idempotentReplay");
        } finally {
            SecurityContextHolder.clearContext();
        }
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
