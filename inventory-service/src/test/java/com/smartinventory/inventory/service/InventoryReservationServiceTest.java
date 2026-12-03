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

import com.smartinventory.inventory.kafka.KafkaProducerService;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.reservation.AllocatorSelector;
import com.smartinventory.inventory.service.reservation.CounterReservationAllocator;
import com.smartinventory.inventory.service.reservation.UnitPoolSkipLockedAllocator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryReservationServiceTest {

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository transactionRepository;

    @Mock
    private KafkaProducerService kafkaProducerService;

    @InjectMocks
    private InventoryReservationService reservationService;

    private InventoryReservationUnit unit1;
    private InventoryReservationUnit unit2;
    private InventoryItem masterItem;

    @BeforeEach
    void setUp() {
        unit1 = new InventoryReservationUnit("SKU-TEST");
        unit1.setId(101L);

        unit2 = new InventoryReservationUnit("SKU-TEST");
        unit2.setId(102L);

        masterItem = new InventoryItem("SKU-TEST", 50, 5, "Warehouse-A");
    }

    @Test
    void reserveStock_shouldSucceed_whenAvailableUnitsExist() {
        when(reservationRepository.findById("RES-123")).thenReturn(Optional.empty());
        when(unitRepository.findBySkuAndStatus("SKU-TEST", InventoryReservationUnit.STATUS_AVAILABLE)).thenReturn(List.of(unit1, unit2));

        var result = reservationService.reserveStock("SKU-TEST", 2, "RES-123", 10);

        assertNotNull(result);
        assertEquals(2, result.quantityReserved());
        assertEquals("RES-123", result.reservationId());
        assertEquals("SKU-TEST", result.sku());
        assertEquals(InventoryReservationUnit.STATUS_RESERVED, unit1.getStatus());
        assertEquals("RES-123", unit1.getReservationId());
        assertNotNull(unit1.getExpiresAt());
        verify(unitRepository, times(1)).saveAll(anyList());
        verify(reservationRepository, times(1)).save(any(InventoryReservation.class));
    }

    @Test
    void reserveStock_idempotency_shouldReturnExistingReservation() {
        Instant exp = Instant.now().plusSeconds(600);
        InventoryReservation existingHeader = new InventoryReservation("RES-EXISTING", "SKU-TEST", 1, exp);
        when(reservationRepository.findById("RES-EXISTING")).thenReturn(Optional.of(existingHeader));

        var result = reservationService.reserveStock("SKU-TEST", 1, "RES-EXISTING", 10);

        assertNotNull(result);
        assertEquals(1, result.quantityReserved());
        assertEquals("RES-EXISTING", result.reservationId());
        verify(unitRepository, never()).findBySkuAndStatus(anyString(), anyString());
    }

    @Test
    void reserveStock_shouldThrowException_whenInsufficientUnits() {
        when(reservationRepository.findById("RES-EMPTY")).thenReturn(Optional.empty());
        when(unitRepository.findBySkuAndStatus("SKU-TEST", InventoryReservationUnit.STATUS_AVAILABLE)).thenReturn(List.of());
        when(inventoryRepository.findBySku("SKU-TEST")).thenReturn(Optional.of(new InventoryItem("SKU-TEST", 0, 5, "Warehouse-A")));

        assertThrows(IllegalArgumentException.class, () ->
                reservationService.reserveStock("SKU-TEST", 5, "RES-EMPTY", 10));
    }

    @Test
    void claimReservation_shouldTransitionReservedToClaimed() {
        unit1.reserve("RES-CLAIM", Instant.now().plusSeconds(300));

        when(unitRepository.findByReservationId("RES-CLAIM")).thenReturn(List.of(unit1));
        when(inventoryRepository.decrementStockIfSufficient("SKU-TEST", 1)).thenReturn(1);
        lenient().when(inventoryRepository.findBySku("SKU-TEST")).thenReturn(Optional.of(masterItem));

        boolean claimed = reservationService.claimReservation("RES-CLAIM");

        assertTrue(claimed);
        assertEquals(InventoryReservationUnit.STATUS_CLAIMED, unit1.getStatus());
        verify(transactionRepository, times(1)).save(any());
        verify(kafkaProducerService, times(1)).sendStockUpdateEvent(any());
    }

    @Test
    void claimReservation_shouldBeIdempotent_whenAlreadyClaimed() {
        unit1.claim();
        when(reservationRepository.findById("RES-ALREADY")).thenReturn(Optional.empty());
        when(unitRepository.findByReservationId("RES-ALREADY")).thenReturn(List.of(unit1));

        boolean claimed = reservationService.claimReservation("RES-ALREADY");

        assertTrue(claimed);
        verify(inventoryRepository, never()).decrementStockIfSufficient(anyString(), anyInt());
    }

    @Test
    void releaseReservation_shouldTransitionBackToAvailable() {
        unit1.reserve("RES-CANCEL", Instant.now().plusSeconds(300));

        when(unitRepository.findByReservationId("RES-CANCEL")).thenReturn(List.of(unit1));

        boolean released = reservationService.releaseReservation("RES-CANCEL");

        assertTrue(released);
        assertEquals(InventoryReservationUnit.STATUS_AVAILABLE, unit1.getStatus());
        assertNull(unit1.getReservationId());
        assertNull(unit1.getExpiresAt());
        verify(unitRepository, times(1)).saveAll(anyList());
    }

    @Test
    void claimReservation_shouldThrowSecurityException_whenCallerNotOwnerAndNotAdmin() {
        InventoryReservation header = new InventoryReservation("RES-OWNED", "SKU-TEST", 1, Instant.now().plusSeconds(300));
        header.setReservedByUser("alice");

        when(reservationRepository.findById("RES-OWNED")).thenReturn(Optional.of(header));

        assertThrows(SecurityException.class, () ->
                reservationService.claimReservation("RES-OWNED", "bob", false));
    }

    @Test
    void releaseReservation_shouldThrowSecurityException_whenCallerNotOwnerAndNotAdmin() {
        InventoryReservation header = new InventoryReservation("RES-OWNED", "SKU-TEST", 1, Instant.now().plusSeconds(300));
        header.setReservedByUser("alice");

        when(reservationRepository.findById("RES-OWNED")).thenReturn(Optional.of(header));

        assertThrows(SecurityException.class, () ->
                reservationService.releaseReservation("RES-OWNED", "bob", false));
    }

    @Test
    void cleanupExpiredReservations_shouldReleaseExpiredUnits() {
        unit1.reserve("RES-EXPIRED", Instant.now().minusSeconds(10));

        when(unitRepository.findByStatusAndExpiresAtBefore(eq(InventoryReservationUnit.STATUS_RESERVED), any(Instant.class)))
                .thenReturn(List.of(unit1));

        reservationService.cleanupExpiredReservations();

        assertEquals(InventoryReservationUnit.STATUS_AVAILABLE, unit1.getStatus());
        assertNull(unit1.getReservationId());
        verify(unitRepository, times(1)).saveAll(anyList());
    }

    @Test
    void cleanupExpiredReservations_shouldReleaseCounterStock_whenKillSwitchOnAndDefaultIsUnitPool() {
        CounterReservationAllocator counterAllocator = new CounterReservationAllocator(inventoryRepository, reservationRepository);
        UnitPoolSkipLockedAllocator poolAllocator = new UnitPoolSkipLockedAllocator(unitRepository, inventoryRepository);
        AllocatorSelector selector = new AllocatorSelector(List.of(poolAllocator, counterAllocator), null, null);

        org.springframework.test.util.ReflectionTestUtils.setField(reservationService, "allocatorSelector", selector);
        org.springframework.test.util.ReflectionTestUtils.setField(reservationService, "killSwitch", true);

        InventoryReservation counterHeader = new InventoryReservation("RES-COUNTER", "SKU-TEST", 3, Instant.now().minusSeconds(10));
        counterHeader.setAllocationStrategy(CounterReservationAllocator.STRATEGY_NAME);

        when(reservationRepository.findTop500ByStatusAndExpiresAtBefore(eq(InventoryReservation.STATUS_PENDING_PAYMENT), any(Instant.class)))
                .thenReturn(List.of(counterHeader));
        lenient().when(reservationRepository.findByStatusAndExpiresAtBefore(eq(InventoryReservation.STATUS_PENDING_PAYMENT), any(Instant.class)))
                .thenReturn(List.of());
        when(reservationRepository.findById("RES-COUNTER")).thenReturn(Optional.of(counterHeader));
        when(reservationRepository.updateStatusAtomic(eq("RES-COUNTER"), anyString(), eq(InventoryReservation.STATUS_PENDING_PAYMENT)))
                .thenReturn(1);
        when(inventoryRepository.releaseCounterStockAtomic("SKU-TEST", 3)).thenReturn(1);

        reservationService.cleanupExpiredReservations();

        verify(inventoryRepository, times(1)).releaseCounterStockAtomic("SKU-TEST", 3);
        verify(reservationRepository, times(1)).updateStatusAtomic("RES-COUNTER", InventoryReservation.STATUS_EXPIRED, InventoryReservation.STATUS_PENDING_PAYMENT);
    }
}
