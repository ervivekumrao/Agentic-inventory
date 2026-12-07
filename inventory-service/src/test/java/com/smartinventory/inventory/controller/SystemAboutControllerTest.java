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

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class SystemAboutControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getAbout_unauthenticated_isRejected() throws Exception {
        mockMvc.perform(get("/api/v1/system/about"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void getAbout_asAuthenticatedViewer_returnsPublicBasicsAndOmitsRuntimeFields() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/system/about"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Smart Inventory"))
                .andExpect(jsonPath("$.version").isNotEmpty())
                .andExpect(jsonPath("$.buildNumber").isNotEmpty())
                .andExpect(jsonPath("$.commit").isNotEmpty())
                .andExpect(jsonPath("$.license").value("Apache-2.0"))
                .andExpect(jsonPath("$.links.documentation").isNotEmpty())
                .andExpect(jsonPath("$.links.source").isNotEmpty())
                .andExpect(jsonPath("$.links.issues").isNotEmpty())
                .andExpect(jsonPath("$.javaVersion").doesNotExist())
                .andExpect(jsonPath("$.javaVendor").doesNotExist())
                .andExpect(jsonPath("$.jvmName").doesNotExist())
                .andExpect(jsonPath("$.springBootVersion").doesNotExist())
                .andExpect(jsonPath("$.osName").doesNotExist())
                .andExpect(jsonPath("$.osVersion").doesNotExist())
                .andExpect(jsonPath("$.osArch").doesNotExist())
                .andExpect(jsonPath("$.availableProcessors").doesNotExist())
                .andExpect(jsonPath("$.maxMemoryMb").doesNotExist())
                .andExpect(jsonPath("$.uptimeSeconds").doesNotExist())
                .andExpect(jsonPath("$.activeProfiles").doesNotExist())
                .andExpect(jsonPath("$.databaseProduct").doesNotExist())
                .andExpect(jsonPath("$.databaseVersion").doesNotExist())
                .andExpect(jsonPath("$.databaseTier").doesNotExist())
                .andExpect(jsonPath("$.databaseDialect").doesNotExist())
                .andExpect(jsonPath("$.reservationStrategy").doesNotExist())
                .andReturn();

        String body = result.getResponse().getContentAsString();
        assertNoSensitiveStrings(body);
    }

    @Test
    void getRuntime_unauthenticated_returns401() throws Exception {
        mockMvc.perform(get("/api/v1/admin/system/runtime"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(roles = "USER")
    void getRuntime_asViewer_returns403() throws Exception {
        mockMvc.perform(get("/api/v1/admin/system/runtime"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getRuntime_asAdmin_returnsRuntimeWithoutOsVersionOrSensitiveStrings() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/admin/system/runtime"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.javaVersion").isNotEmpty())
                .andExpect(jsonPath("$.javaVendor").isNotEmpty())
                .andExpect(jsonPath("$.springBootVersion").isNotEmpty())
                .andExpect(jsonPath("$.osName").isNotEmpty())
                .andExpect(jsonPath("$.osArch").isNotEmpty())
                .andExpect(jsonPath("$.osVersion").doesNotExist())
                .andExpect(jsonPath("$.availableProcessors").isNumber())
                .andExpect(jsonPath("$.maxMemoryMb").isNumber())
                .andExpect(jsonPath("$.uptimeSeconds").isNumber())
                .andExpect(jsonPath("$.activeProfiles").isArray())
                .andExpect(jsonPath("$.databaseProduct").isNotEmpty())
                .andExpect(jsonPath("$.databaseVersion").isNotEmpty())
                .andExpect(jsonPath("$.databaseTier").isNotEmpty())
                .andExpect(jsonPath("$.databaseDialect").isNotEmpty())
                .andExpect(jsonPath("$.reservationStrategy").value("UNIT_POOL_SKIP_LOCKED"))
                .andExpect(jsonPath("$.dependencies.kafka").isNotEmpty())
                .andExpect(jsonPath("$.dependencies.catalog").isNotEmpty())
                .andExpect(jsonPath("$.dependencies.forecasting").isNotEmpty())
                .andReturn();

        assertNoSensitiveStrings(result.getResponse().getContentAsString());
    }

    @Test
    @WithMockUser(roles = "USER")
    void getTools_asViewer_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/v1/system/tools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void getTools_asManager_returnsEmptyList() throws Exception {
        mockMvc.perform(get("/api/v1/system/tools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getTools_asAdmin_returnsConfiguredTools() throws Exception {
        mockMvc.perform(get("/api/v1/system/tools"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$[0].id").value("catalog-service"))
                .andExpect(jsonPath("$[1].id").value("forecasting-service"))
                .andExpect(jsonPath("$[2].id").value("grafana"))
                .andExpect(jsonPath("$[3].id").value("prometheus"));
    }

    private static void assertNoSensitiveStrings(String json) {
        String lower = json.toLowerCase();
        assertThat(lower).doesNotContain("password");
        assertThat(lower).doesNotContain("secret");
        assertThat(lower).doesNotContain("jdbc:");
        assertThat(lower).doesNotContain("token");
        assertThat(lower).doesNotContain("/home/");
        assertThat(lower).doesNotContain("/app/");
    }
}
