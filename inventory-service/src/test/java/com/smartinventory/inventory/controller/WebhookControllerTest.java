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

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.ConsumedEventRepository;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:webhook_test_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.sql.init.mode=never",
        "spring.kafka.listener.auto-startup=false",
        "inventory.webhook.secret=test-webhook-secret-123"
})
@AutoConfigureMockMvc
class WebhookControllerTest {

    private static final String SECRET = "test-webhook-secret-123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private StockTransactionRepository transactionRepository;

    @Autowired
    private ConsumedEventRepository consumedEventRepository;

    @BeforeEach
    void setUp() {
        consumedEventRepository.deleteAll();
        transactionRepository.deleteAll();
        inventoryRepository.deleteAll();
        inventoryRepository.save(new InventoryItem("WEBHOOK-SKU-1", 50, 5, "Central-Hub"));
    }

    @Test
    void invalidSignature_returns401ProblemJson() throws Exception {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String body = """
                {"eventId":"evt-bad-sig","sku":"WEBHOOK-SKU-1","quantityChange":5,"transactionType":"IN"}
                """;

        mockMvc.perform(post("/api/v1/webhooks/sap")
                        .header("X-Webhook-Timestamp", ts)
                        .header("X-Webhook-Signature", "sha256=deadbeef")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.detail").exists());

        assertThat(inventoryRepository.findBySku("WEBHOOK-SKU-1").orElseThrow().getQuantity()).isEqualTo(50);
        assertThat(transactionRepository.findBySku("WEBHOOK-SKU-1")).isEmpty();
    }

    @Test
    void staleTimestampOutside5MinWindow_returns401ProblemJson() throws Exception {
        String staleTs = String.valueOf(Instant.now().minusSeconds(600).getEpochSecond());
        String body = """
                {"eventId":"evt-stale","sku":"WEBHOOK-SKU-1","quantityChange":5,"transactionType":"IN"}
                """;
        String sig = "sha256=" + WebhookController.computeHmacHex(SECRET, staleTs + "." + body);

        mockMvc.perform(post("/api/v1/webhooks/sap")
                        .header("X-Webhook-Timestamp", staleTs)
                        .header("X-Webhook-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void validSignedWebhook_createsSingleLedgerRow_andReplayIsIdempotent() throws Exception {
        String ts = String.valueOf(Instant.now().getEpochSecond());
        String body = """
                {"eventId":"evt-sap-100","sku":"WEBHOOK-SKU-1","quantityChange":12,"transactionType":"IN"}
                """;
        String sig = "sha256=" + WebhookController.computeHmacHex(SECRET, ts + "." + body);

        mockMvc.perform(post("/api/v1/webhooks/sap")
                        .header("X-Webhook-Timestamp", ts)
                        .header("X-Webhook-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.sku").value("WEBHOOK-SKU-1"))
                .andExpect(jsonPath("$.newQuantity").value(62));

        // Duplicate replay of the same eventId must be ignored idempotently
        mockMvc.perform(post("/api/v1/webhooks/sap")
                        .header("X-Webhook-Timestamp", ts)
                        .header("X-Webhook-Signature", sig)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DUPLICATE_IGNORED"))
                .andExpect(jsonPath("$.eventId").value("evt-sap-100"));

        InventoryItem updated = inventoryRepository.findBySku("WEBHOOK-SKU-1").orElseThrow();
        assertThat(updated.getQuantity()).isEqualTo(62);

        List<StockTransaction> txs = transactionRepository.findBySku("WEBHOOK-SKU-1");
        assertThat(txs).hasSize(1);
        assertThat(txs.get(0).getCreatedBy()).isEqualTo("WEBHOOK:sap");
        assertThat(txs.get(0).getSource()).isEqualTo("WEBHOOK:SAP");
        assertThat(txs.get(0).getReferenceId()).isEqualTo("WEBHOOK:sap:evt-sap-100");
    }
}
