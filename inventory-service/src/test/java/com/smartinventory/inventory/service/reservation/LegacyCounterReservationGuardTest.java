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

package com.smartinventory.inventory.service.reservation;

import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@SpringBootTest
class LegacyCounterReservationGuardTest {

    @Autowired
    private InventoryReservationRepository reservationRepository;

    @Autowired
    private LegacyCounterReservationGuard realGuard;

    @BeforeEach
    void cleanReservations() {
        reservationRepository.deleteAllInBatch();
    }

    @Test
    @DisplayName("Refuses startup when non-terminal COUNTER reservations exist")
    void validate_throwsWhenNonTerminalCounterReservationsExist() {
        InventoryReservationRepository mockRepo = mock(InventoryReservationRepository.class);
        when(mockRepo.countNonTerminalByAllocationStrategy(
                LegacyCounterReservationGuard.LEGACY_COUNTER_STRATEGY,
                LegacyCounterReservationGuard.TERMINAL_STATUSES
        )).thenReturn(3L);

        LegacyCounterReservationGuard guard = new LegacyCounterReservationGuard(mockRepo);
        IllegalStateException ex = assertThrows(IllegalStateException.class, guard::validate);
        assertEquals("Drain or expire 3 COUNTER reservations before upgrading.", ex.getMessage());
    }

    @Test
    @DisplayName("Ignores terminal COUNTER rows and fails only when PENDING_PAYMENT COUNTER rows exist in DB")
    void validate_ignoresTerminalRowsAndCountsPendingRowsInDb() {
        InventoryReservation completed = new InventoryReservation("CTR-DONE", "SKU-1", 1, Instant.now().plusSeconds(60));
        completed.setAllocationStrategy("COUNTER");
        completed.setStatus(InventoryReservation.STATUS_COMPLETED);

        InventoryReservation failed = new InventoryReservation("CTR-FAIL", "SKU-1", 1, Instant.now().plusSeconds(60));
        failed.setAllocationStrategy("COUNTER");
        failed.setStatus(InventoryReservation.STATUS_FAILED);

        InventoryReservation expired = new InventoryReservation("CTR-EXP", "SKU-1", 1, Instant.now().minusSeconds(60));
        expired.setAllocationStrategy("COUNTER");
        expired.setStatus(InventoryReservation.STATUS_EXPIRED);

        InventoryReservation unitPoolPending = new InventoryReservation("POOL-PENDING", "SKU-1", 1, Instant.now().plusSeconds(60));
        unitPoolPending.setAllocationStrategy(UnitPoolSkipLockedAllocator.STRATEGY_NAME);
        unitPoolPending.setStatus(InventoryReservation.STATUS_PENDING_PAYMENT);

        reservationRepository.saveAll(List.of(completed, failed, expired, unitPoolPending));

        assertDoesNotThrow(() -> realGuard.validate());

        InventoryReservation pendingCounter = new InventoryReservation("CTR-PENDING", "SKU-1", 2, Instant.now().plusSeconds(60));
        pendingCounter.setAllocationStrategy("COUNTER");
        pendingCounter.setStatus(InventoryReservation.STATUS_PENDING_PAYMENT);
        reservationRepository.save(pendingCounter);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> realGuard.validate());
        assertEquals("Drain or expire 1 COUNTER reservations before upgrading.", ex.getMessage());
    }
}
