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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.model.LocationEntity;
import com.smartinventory.inventory.repository.LocationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.context.annotation.Import;
import com.smartinventory.inventory.config.SecurityConfig;

@WebMvcTest(LocationController.class)
@Import(SecurityConfig.class)
class LocationControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private LocationRepository locationRepository;

    @Test
    @WithMockUser
    void getAllLocations_shouldReturnList() throws Exception {
        LocationEntity loc = new LocationEntity("WH-MAIN", "Main Warehouse", "WAREHOUSE", 10000);
        when(locationRepository.findAll()).thenReturn(List.of(loc));

        mockMvc.perform(get("/api/inventory/locations"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").value("WH-MAIN"))
                .andExpect(jsonPath("$[0].name").value("Main Warehouse"));
    }

    @Test
    @WithMockUser(username = "admin", roles = {"ADMIN"})
    void createLocation_shouldReturnCreated_forAdmin() throws Exception {
        LocationEntity loc = new LocationEntity("WH-NORTH", "North Hub", "WAREHOUSE", 5000);
        when(locationRepository.existsByCode("WH-NORTH")).thenReturn(false);
        when(locationRepository.save(any(LocationEntity.class))).thenReturn(loc);

        Map<String, Object> req = Map.of(
                "code", "WH-NORTH",
                "name", "North Hub",
                "type", "WAREHOUSE",
                "capacity", 5000
        );

        mockMvc.perform(post("/api/inventory/locations")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value("WH-NORTH"));
    }

    @Test
    @WithMockUser(username = "operator", roles = {"ENTRY_OPERATOR"})
    void createLocation_shouldReturnForbidden_forEntryOperator() throws Exception {
        Map<String, Object> req = Map.of(
                "code", "WH-NORTH",
                "name", "North Hub"
        );

        mockMvc.perform(post("/api/inventory/locations")
                .with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(req)))
                .andExpect(status().isForbidden());
    }
}
