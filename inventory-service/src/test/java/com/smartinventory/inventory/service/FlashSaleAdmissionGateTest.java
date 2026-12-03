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

package com.smartinventory.inventory.service;

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ValueOperations;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FlashSaleAdmissionGateTest {

    @Mock
    private org.springframework.data.redis.core.StringRedisTemplate redisTemplate;

    @Mock
    private ValueOperations<String, String> valueOperations;

    @Mock
    private InventoryRepository inventoryRepository;

    private FlashSaleAdmissionGate gate;

    @BeforeEach
    void setUp() {
        gate = new FlashSaleAdmissionGate(redisTemplate, inventoryRepository);
    }

    @Test
    void tryAdmitRequest_coldKey_syncsFromDatabase() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.decrement("flash_sale:tokens:SKU-COLD", 2)).thenReturn(null).thenReturn(98L);
        when(inventoryRepository.findBySku("SKU-COLD")).thenReturn(Optional.of(new InventoryItem("SKU-COLD", 100, 10, "WH-MAIN")));
        when(valueOperations.setIfAbsent(eq("flash_sale:tokens:SKU-COLD"), eq("100"), any())).thenReturn(true);

        boolean admitted = gate.tryAdmitRequest("SKU-COLD", 2);

        assertTrue(admitted);
        verify(inventoryRepository).findBySku("SKU-COLD");
        verify(valueOperations, times(2)).decrement("flash_sale:tokens:SKU-COLD", 2);
    }

    @Test
    void tryAdmitRequest_whenDepleted_returnsFalse() {
        when(redisTemplate.opsForValue()).thenReturn(valueOperations);
        when(valueOperations.decrement("flash_sale:tokens:SKU-DEPLETED", 5)).thenReturn(-1L);

        boolean admitted = gate.tryAdmitRequest("SKU-DEPLETED", 5);

        assertFalse(admitted);
        verify(valueOperations).increment("flash_sale:tokens:SKU-DEPLETED", 5);
    }

    @Test
    void handleFallback_failsOpenByDefault() {
        FlashSaleAdmissionGate gateWithoutRedis = new FlashSaleAdmissionGate(null, inventoryRepository);
        boolean admitted = gateWithoutRedis.tryAdmitRequest("SKU-TEST", 1);
        assertTrue(admitted, "Should fail open when Redis is unavailable");
    }
}
