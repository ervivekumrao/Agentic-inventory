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

package com.smartinventory.integration.inventory;

import com.smartinventory.integration.support.AbstractDatabaseIT;
import com.smartinventory.inventory.InventoryApplication;
import com.smartinventory.inventory.dto.AuthRequest;
import com.smartinventory.inventory.dto.AuthResponse;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = InventoryApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InventoryModuleIntegrationTest extends AbstractDatabaseIT {

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private InventoryRepository inventoryRepository;

    private String adminToken;

    @BeforeEach
    void setUp() {
        inventoryRepository.deleteAll();
        ResponseEntity<AuthResponse> authResponse = restTemplate.postForEntity(
                "/api/auth/login",
                new AuthRequest("admin", "admin123"),
                AuthResponse.class
        );
        assertEquals(HttpStatus.OK, authResponse.getStatusCode());
        assertNotNull(authResponse.getBody());
        adminToken = authResponse.getBody().getAccessToken();
    }

    @Test
    void testInventoryModuleEndToEnd() {
        InventoryItem item = new InventoryItem("SKU-MOD-001", 150, 20, "Warehouse-B");
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.setBearerAuth(adminToken);

        ResponseEntity<InventoryItem> response = restTemplate
                .postForEntity("/api/inventory", new HttpEntity<>(item, headers), InventoryItem.class);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("SKU-MOD-001", response.getBody().getSku());
        assertEquals(150, response.getBody().getQuantity());
    }
}
