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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Verifies R3-F / T4.2 HttpOnly cookie session authentication and double-submit CSRF enforcement.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:csrf_security_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.sql.init.mode=never"
})
@AutoConfigureMockMvc
class CsrfSecurityTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    void cookieAuthenticatedMutationWithoutCsrfReturns403_andWithDoubleSubmitTokenSucceeds() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie accessCookie = loginResult.getResponse().getCookie("accessToken");
        Cookie refreshCookie = loginResult.getResponse().getCookie("refreshToken");
        assertThat(accessCookie).isNotNull();
        assertThat(accessCookie.isHttpOnly()).isTrue();
        assertThat(refreshCookie).isNotNull();
        assertThat(refreshCookie.isHttpOnly()).isTrue();

        // Cookie auth works on GET /api/auth/me and triggers XSRF-TOKEN cookie issuance
        MvcResult csrfResult = mockMvc.perform(get("/api/auth/csrf").cookie(accessCookie))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = csrfResult.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();
        assertThat(xsrfCookie.isHttpOnly()).isFalse();

        mockMvc.perform(get("/api/auth/me").cookie(accessCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("admin"));

        String uniqueSku = "CSRF-SKU-" + System.nanoTime();
        String itemJson = "{\"sku\":\"" + uniqueSku + "\",\"quantity\":5,\"reorderThreshold\":2,\"warehouseLocation\":\"WH-1\"}";

        // Missing X-XSRF-TOKEN header must fail with 403 Forbidden
        mockMvc.perform(post("/api/inventory")
                        .cookie(accessCookie, xsrfCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemJson))
                .andExpect(status().isForbidden());

        // Valid X-XSRF-TOKEN matching XSRF-TOKEN cookie succeeds
        mockMvc.perform(post("/api/inventory")
                        .cookie(accessCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(uniqueSku));

        // Logout requires CSRF and clears both cookies
        mockMvc.perform(post("/api/auth/logout").cookie(accessCookie, xsrfCookie))
                .andExpect(status().isForbidden());

        MvcResult logoutResult = mockMvc.perform(post("/api/auth/logout")
                        .cookie(accessCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue()))
                .andExpect(status().isOk())
                .andReturn();
        Cookie clearedAccess = logoutResult.getResponse().getCookie("accessToken");
        Cookie clearedRefresh = logoutResult.getResponse().getCookie("refreshToken");
        assertThat(clearedAccess).isNotNull();
        assertThat(clearedAccess.getMaxAge()).isZero();
        assertThat(clearedRefresh).isNotNull();
        assertThat(clearedRefresh.getMaxAge()).isZero();
    }

    @Test
    void statelessBearerServiceCallBypassesCsrfCheck() throws Exception {
        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"admin123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode body = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String bearer = body.get("accessToken").asText();

        String uniqueSku = "BEARER-SKU-" + System.nanoTime();
        String itemJson = "{\"sku\":\"" + uniqueSku + "\",\"quantity\":8,\"reorderThreshold\":2,\"warehouseLocation\":\"WH-1\"}";

        mockMvc.perform(post("/api/inventory")
                        .header("Authorization", "Bearer " + bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(itemJson))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(uniqueSku));
    }

    @Test
    void operatorCookieSessionCanCreateAndAdjustStockViaV1Api() throws Exception {
        MvcResult csrfBoot = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie xsrfCookie = csrfBoot.getResponse().getCookie("XSRF-TOKEN");
        assertThat(xsrfCookie).isNotNull();

        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/login")
                        .cookie(xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"operator\",\"password\":\"operator123\"}"))
                .andExpect(status().isOk())
                .andReturn();

        Cookie accessCookie = loginResult.getResponse().getCookie("accessToken");
        assertThat(accessCookie).isNotNull();

        String sku = "E2E-OP-" + System.nanoTime();
        String createBody = "{\"sku\":\"" + sku + "\",\"quantity\":10,\"reorderThreshold\":5,\"warehouseLocation\":\"Warehouse-North\"}";
        mockMvc.perform(post("/api/v1/inventory")
                        .cookie(accessCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value(sku));

        String adjustBody = "{\"quantityChange\":5,\"transactionType\":\"ADJUSTMENT\",\"referenceId\":\"E2E-PO-900\"}";
        mockMvc.perform(post("/api/v1/inventory/" + sku + "/adjust")
                        .cookie(accessCookie, xsrfCookie)
                        .header("X-XSRF-TOKEN", xsrfCookie.getValue())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(adjustBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.quantity").value(15));

        mockMvc.perform(get("/api/v1/inventory/" + sku + "/transactions?page=0&size=10")
                        .cookie(accessCookie, xsrfCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2));
    }
}
