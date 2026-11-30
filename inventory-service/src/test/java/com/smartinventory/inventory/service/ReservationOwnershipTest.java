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

import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ReservationOwnershipTest {

    private InventoryReservationUnitRepository unitRepository;
    private InventoryReservationRepository reservationRepository;
    private InventoryRepository inventoryRepository;
    private StockTransactionRepository transactionRepository;

    private InventoryReservationService service;

    @BeforeEach
    void setUp() {
        unitRepository = mock(InventoryReservationUnitRepository.class);
        reservationRepository = mock(InventoryReservationRepository.class);
        inventoryRepository = mock(InventoryRepository.class);
        transactionRepository = mock(StockTransactionRepository.class);

        service = new InventoryReservationService(
                unitRepository,
                reservationRepository,
                inventoryRepository,
                transactionRepository,
                null,
                null,
                null,
                null
        );
    }

    @Test
    void testClaimReservation_DifferentUserNonAdmin_ThrowsSecurityException() {
        String reservationId = "RES-OWNER-789";
        InventoryReservation header = new InventoryReservation(reservationId, "SKU-OWNER", 1, Instant.now().plusSeconds(600));
        header.setReservedByUser("userA");

        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(header));

        assertThrows(SecurityException.class, () -> {
            service.claimReservation(reservationId, "userB", false);
        });
    }

    @Test
    void testReleaseReservation_DifferentUserNonAdmin_ThrowsSecurityException() {
        String reservationId = "RES-OWNER-789";
        InventoryReservation header = new InventoryReservation(reservationId, "SKU-OWNER", 1, Instant.now().plusSeconds(600));
        header.setReservedByUser("userA");

        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(header));

        assertThrows(SecurityException.class, () -> {
            service.releaseReservation(reservationId, "userB", false);
        });
    }

    @Test
    void testClaimReservation_SameUserNonAdmin_SucceedsCheckingUnits() {
        String reservationId = "RES-OWNER-100";
        InventoryReservation header = new InventoryReservation(reservationId, "SKU-OWNER", 1, Instant.now().plusSeconds(600));
        header.setReservedByUser("userA");

        when(reservationRepository.findById(reservationId)).thenReturn(Optional.of(header));

        // When user matches, it proceeds past ownership validation
        assertDoesNotThrow(() -> {
            service.claimReservation(reservationId, "userA", false);
        });
    }
}
