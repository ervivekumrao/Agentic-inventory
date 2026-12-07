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

package com.ai.inventory.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BrandingControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void getPublicBranding_unauthenticated_returns200AndCacheHeader() throws Exception {
        mockMvc.perform(get("/api/v1/public/branding"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=300, public"))
                .andExpect(jsonPath("$.productName").value("Agentic Inventory"))
                .andExpect(jsonPath("$.shortName").value("Agentic Inventory"))
                .andExpect(jsonPath("$.tagline").value(""))
                .andExpect(jsonPath("$.organization").value(""))
                .andExpect(jsonPath("$.supportUrl").value(""))
                .andExpect(jsonPath("$.emailDomain").value("example.com"))
                .andExpect(jsonPath("$.customLogo").value(false));
    }
}
