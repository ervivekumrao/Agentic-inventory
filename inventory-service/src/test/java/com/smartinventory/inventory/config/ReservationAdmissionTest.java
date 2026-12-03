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

package com.smartinventory.inventory.config;

import com.smartinventory.inventory.exception.ReservationCongestionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ReservationAdmissionTest {

    private ReservationProperties properties;
    private ReservationAdmission admission;

    @BeforeEach
    void setUp() {
        properties = new ReservationProperties();
        properties.setMaxConcurrent(5);
        properties.setPerSkuMaxConcurrent(2);
        admission = new ReservationAdmission(properties, null);
    }

    @Test
    @DisplayName("Per-SKU burst throttling isolates busy SKU while cold SKU succeeds")
    void testPerSkuIsolation() {
        // SKU A takes both allowed per-SKU permits
        ReservationAdmission.Permit permitA1 = admission.acquire("SKU-A");
        ReservationAdmission.Permit permitA2 = admission.acquire("SKU-A");

        // Third attempt for SKU-A throws ReservationCongestionException
        assertThrows(ReservationCongestionException.class, () -> admission.acquire("SKU-A"));

        // SKU-B still has available permits
        assertDoesNotThrow(() -> {
            try (ReservationAdmission.Permit permitB1 = admission.acquire("SKU-B")) {
                assertNotNull(permitB1);
            }
        });

        // Releasing permitA1 allows SKU-A to succeed again
        permitA1.close();
        assertDoesNotThrow(() -> {
            try (ReservationAdmission.Permit permitA3 = admission.acquire("SKU-A")) {
                assertNotNull(permitA3);
            }
        });

        permitA2.close();
    }

    @Test
    @DisplayName("Global capacity limit rejects when overall limit reached")
    void testGlobalLimit() {
        List<ReservationAdmission.Permit> permits = new ArrayList<>();
        // Take permits across different SKUs up to global max (5)
        for (int i = 1; i <= 5; i++) {
            permits.add(admission.acquire("SKU-" + i));
        }

        // 6th request fails due to global limit
        assertThrows(ReservationCongestionException.class, () -> admission.acquire("SKU-6"));

        // Release one permit
        permits.get(0).close();

        // Now SKU-6 succeeds
        assertDoesNotThrow(() -> {
            try (ReservationAdmission.Permit p = admission.acquire("SKU-6")) {
                assertNotNull(p);
            }
        });

        for (int i = 1; i < permits.size(); i++) {
            permits.get(i).close();
        }
    }
}
