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

package com.smartinventory.inventory.security;

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.dialect.QueryDialect;
import com.smartinventory.inventory.db.dialect.QueryDialectFactory;
import com.smartinventory.inventory.dto.CreateInventoryItemRequest;
import com.smartinventory.inventory.dto.CreateLocationRequest;
import com.smartinventory.inventory.dto.CreateSupplierRequest;
import com.smartinventory.inventory.dto.StockAdjustmentRequest;
import com.smartinventory.inventory.security.sqli.SqlInjectionDetector;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * T4.4: Verifies explicit allow-list validation (no heuristic @NoSqlInjection blocking on
 * legitimate business inputs like O'BRIEN-1) and parameterised dialect SQL generation.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:t44_validation_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class InputValidationAndParameterizedSqlTest {

    @Autowired
    private MockMvc mockMvc;

    private Validator validator;

    @BeforeEach
    void setUp() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            validator = factory.getValidator();
        }
    }

    @Test
    void allowListValidation_acceptsLegitimateApostropheAndSpecialNames_andEnforcesSkuPattern() {
        CreateInventoryItemRequest validItem = new CreateInventoryItemRequest(
                "SKU-01.A_B/2", 10, 2, "O'BRIEN-1 Depot #2 (North)");
        assertThat(validator.validate(validItem)).isEmpty();

        CreateInventoryItemRequest invalidSku = new CreateInventoryItemRequest(
                "BAD SKU; DROP", 10, 2, "WH-1");
        Set<ConstraintViolation<CreateInventoryItemRequest>> skuViolations = validator.validate(invalidSku);
        assertThat(skuViolations).isNotEmpty();

        CreateSupplierRequest supplier = new CreateSupplierRequest(
                "SUP-OBRIEN", "O'Brien OR Sons -- Supply", "orders@obrien-supply.example", 5);
        assertThat(validator.validate(supplier)).isEmpty();

        CreateLocationRequest location = new CreateLocationRequest(
                "WH-OBRIEN-1", "O'Brien Hub #1", "WAREHOUSE", 500);
        assertThat(validator.validate(location)).isEmpty();

        StockAdjustmentRequest adjustment = new StockAdjustmentRequest(
                5, "IN", "PO-O'BRIEN-1");
        assertThat(validator.validate(adjustment)).isEmpty();
    }

    @Test
    void allDialects_generateParameterizedBindPlaceholdersForPaginationAndTopQueries() {
        QueryDialectFactory factory = new QueryDialectFactory();
        for (DatabaseType dbType : DatabaseType.values()) {
            QueryDialect dialect = factory.getDialect(dbType);
            String pagination = dialect.getPaginationClause(25, 50);
            assertThat(pagination).contains("?");
            assertThat(pagination).doesNotContain("25").doesNotContain("50");

            String topQuery = dialect.getTopStockItemsQuery(17);
            assertThat(topQuery).contains("?");
            assertThat(topQuery).doesNotContain("17");
        }
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void createAndSearchWithApostropheValues_succeedsSafelyViaParameterizedQueries() throws Exception {
        String supplierJson = """
                {
                  "code": "SUP-OBRIEN-1",
                  "name": "O'BRIEN-1 Logistics & Co",
                  "contactEmail": "ops@obrien.example",
                  "leadTimeDays": 3
                }
                """;
        mockMvc.perform(post("/api/inventory/suppliers")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(supplierJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("O'BRIEN-1 Logistics & Co"));

        String itemJson = """
                {
                  "sku": "OBRIEN-SKU-1/A",
                  "quantity": 12,
                  "reorderThreshold": 3,
                  "warehouseLocation": "O'BRIEN-1"
                }
                """;
        mockMvc.perform(post("/api/inventory")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("OBRIEN-SKU-1/A"))
                .andExpect(jsonPath("$.warehouseLocation").value("O'BRIEN-1"));

        // Log-only signal returns true for SQLi-like search text, but search remains non-blocking & safe
        assertThat(SqlInjectionDetector.logIfSuspicious("' OR '1'='1", "q")).isTrue();
        mockMvc.perform(get("/api/inventory").param("q", "' OR '1'='1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isEmpty());
    }
}
