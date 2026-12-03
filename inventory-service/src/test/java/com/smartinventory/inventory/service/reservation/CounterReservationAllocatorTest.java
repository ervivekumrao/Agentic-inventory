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
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.service.InventoryReservationService.ReservationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CounterReservationAllocatorTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @InjectMocks
    private CounterReservationAllocator allocator;

    private final String SKU = "SKU-COUNTER-1";

    @BeforeEach
    void setUp() {
    }

    @Test
    @DisplayName("Allocate stock succeeds when sufficient quantity exists")
    void testAllocateSuccess() {
        when(inventoryRepository.reserveCounterStockAtomic(SKU, 2)).thenReturn(1);

        ReservationResult result = allocator.allocate(SKU, 2, "RES-1", Instant.now().plusSeconds(600), "user1");

        assertNotNull(result);
        assertEquals("RES-1", result.reservationId());
        assertEquals(2, result.quantityReserved());
        assertEquals("COUNTER", allocator.strategyName());
    }

    @Test
    @DisplayName("Allocate throws IllegalArgumentException when stock is insufficient")
    void testAllocateInsufficientStock() {
        when(inventoryRepository.reserveCounterStockAtomic(SKU, 10)).thenReturn(0);

        assertThrows(IllegalArgumentException.class, () ->
                allocator.allocate(SKU, 10, "RES-2", Instant.now().plusSeconds(600), "user1"));
    }

    @Test
    @DisplayName("Release counter reservation restores stock")
    void testReleaseSuccess() {
        InventoryReservation header = new InventoryReservation("RES-3", SKU, 3, Instant.now().plusSeconds(600));
        header.setAllocationStrategy("COUNTER");

        when(reservationRepository.findById("RES-3")).thenReturn(Optional.of(header));
        when(reservationRepository.updateStatusAtomic("RES-3", InventoryReservation.STATUS_FAILED, InventoryReservation.STATUS_PENDING_PAYMENT)).thenReturn(1);
        when(inventoryRepository.releaseCounterStockAtomic(SKU, 3)).thenReturn(1);

        boolean released = allocator.release("RES-3");

        assertTrue(released);
        verify(inventoryRepository, times(1)).releaseCounterStockAtomic(SKU, 3);
    }

    @Test
    @DisplayName("Release after claim fails and does not alter stock")
    void testReleaseAfterClaimFails() {
        InventoryReservation header = new InventoryReservation("RES-CLAIMED", SKU, 3, Instant.now().plusSeconds(600));
        header.setStatus(InventoryReservation.STATUS_COMPLETED);

        when(reservationRepository.findById("RES-CLAIMED")).thenReturn(Optional.of(header));

        boolean released = allocator.release("RES-CLAIMED");

        assertFalse(released, "Releasing a completed reservation must return false");
        verify(inventoryRepository, never()).releaseCounterStockAtomic(anyString(), anyInt());
    }

    @Test
    @DisplayName("Claim counter reservation decrements reserved quantity")
    void testClaimSuccess() {
        InventoryReservation header = new InventoryReservation("RES-4", SKU, 2, Instant.now().plusSeconds(600));
        header.setAllocationStrategy("COUNTER");

        when(reservationRepository.findById("RES-4")).thenReturn(Optional.of(header));
        when(reservationRepository.updateStatusAtomic("RES-4", InventoryReservation.STATUS_COMPLETED, InventoryReservation.STATUS_PENDING_PAYMENT)).thenReturn(1);
        when(inventoryRepository.claimCounterStockAtomic(SKU, 2)).thenReturn(1);

        int claimed = allocator.claim("RES-4");

        assertEquals(2, claimed);
        verify(inventoryRepository, times(1)).claimCounterStockAtomic(SKU, 2);
    }

    @Test
    @DisplayName("Claim counter reservation throws IllegalStateException when stock atomic update fails")
    void testClaimThrowsIllegalStateExceptionWhenStockAtomicFails() {
        InventoryReservation header = new InventoryReservation("RES-FAIL", SKU, 5, Instant.now().plusSeconds(600));
        header.setAllocationStrategy("COUNTER");

        when(reservationRepository.findById("RES-FAIL")).thenReturn(Optional.of(header));
        when(reservationRepository.updateStatusAtomic("RES-FAIL", InventoryReservation.STATUS_COMPLETED, InventoryReservation.STATUS_PENDING_PAYMENT)).thenReturn(1);
        when(inventoryRepository.claimCounterStockAtomic(SKU, 5)).thenReturn(0);

        assertThrows(IllegalStateException.class, () -> allocator.claim("RES-FAIL"));
    }

    @Test
    @DisplayName("Claim after release or expiry fails")
    void testClaimAfterReleaseFails() {
        InventoryReservation header = new InventoryReservation("RES-EXPIRED", SKU, 2, Instant.now().minusSeconds(60));
        header.setStatus(InventoryReservation.STATUS_EXPIRED);

        when(reservationRepository.findById("RES-EXPIRED")).thenReturn(Optional.of(header));

        int claimed = allocator.claim("RES-EXPIRED");

        assertEquals(-1, claimed, "Claiming an expired/failed reservation must return -1");
        verify(inventoryRepository, never()).claimCounterStockAtomic(anyString(), anyInt());
    }

    @Test
    @DisplayName("20 concurrent threads trying to over-reserve a 10-unit stock: exactly 10 succeed, 10 fail, zero negative stock")
    void testConcurrentOverReservation() throws InterruptedException {
        AtomicInteger remainingStock = new AtomicInteger(10);
        AtomicInteger reservedStock = new AtomicInteger(0);

        lenient().when(inventoryRepository.reserveCounterStockAtomic(eq(SKU), eq(1)))
                .thenAnswer(invocation -> {
                    synchronized (remainingStock) {
                        if (remainingStock.get() >= 1) {
                            remainingStock.decrementAndGet();
                            reservedStock.incrementAndGet();
                            return 1;
                        }
                        return 0;
                    }
                });

        int totalThreads = 20;
        ExecutorService executor = Executors.newFixedThreadPool(totalThreads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(totalThreads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);

        for (int i = 0; i < totalThreads; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    allocator.allocate(SKU, 1, UUID.randomUUID().toString(), Instant.now().plusSeconds(600), "user");
                    successCount.incrementAndGet();
                } catch (IllegalArgumentException ex) {
                    failureCount.incrementAndGet();
                } catch (Exception ex) {
                    fail("Unexpected error: " + ex.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertEquals(10, successCount.get(), "Exactly 10 reservations must succeed");
        assertEquals(10, failureCount.get(), "Exactly 10 reservations must fail with insufficient stock");
        assertEquals(0, remainingStock.get(), "Remaining stock must be 0");
        assertEquals(10, reservedStock.get(), "Reserved stock must be 10");
    }
}
