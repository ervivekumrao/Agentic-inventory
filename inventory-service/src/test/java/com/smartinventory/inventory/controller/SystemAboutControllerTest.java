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
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "USER")
    void getAbout_asAuthenticatedViewer_returnsBuildJvmAndDbInfo() throws Exception {
        mockMvc.perform(get("/api/v1/system/about"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Smart Inventory"))
                .andExpect(jsonPath("$.version").isNotEmpty())
                .andExpect(jsonPath("$.buildNumber").isNotEmpty())
                .andExpect(jsonPath("$.license").value("Apache-2.0"))
                .andExpect(jsonPath("$.javaVersion").isNotEmpty())
                .andExpect(jsonPath("$.jvmName").isNotEmpty())
                .andExpect(jsonPath("$.springBootVersion").isNotEmpty())
                .andExpect(jsonPath("$.osName").isNotEmpty())
                .andExpect(jsonPath("$.availableProcessors").isNumber())
                .andExpect(jsonPath("$.maxMemoryMb").isNumber())
                .andExpect(jsonPath("$.databaseProduct").isNotEmpty())
                .andExpect(jsonPath("$.reservationStrategy").value("UNIT_POOL_SKIP_LOCKED"));
    }
}
