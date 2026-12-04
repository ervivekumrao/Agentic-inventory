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
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class MultiLoggerControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getAllLoggers_unauthenticated_shouldBeForbiddenOrUnauthorized() throws Exception {
        mockMvc.perform(get("/api/admin/multi-loggers"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void getAllLoggers_asAdmin_shouldReturnAggregatedLoggers() throws Exception {
        mockMvc.perform(get("/api/admin/multi-loggers"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.services").exists())
                .andExpect(jsonPath("$.loggers").exists());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void updateLoggerLevel_inventoryService_shouldModifyLogLevel() throws Exception {
        String serviceId = "inventory-service";
        String loggerName = "com.smartinventory.inventory.controller.MultiLoggerController";

        mockMvc.perform(post("/api/admin/multi-loggers/" + serviceId + "/" + loggerName)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"configuredLevel\":\"DEBUG\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configuredLevel").value("DEBUG"));

        // Revert to default
        mockMvc.perform(post("/api/admin/multi-loggers/" + serviceId + "/" + loggerName)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }
}
