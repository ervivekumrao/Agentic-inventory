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
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.reservation.UnitPoolSkipLockedAllocator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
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
class FlashSaleHardeningConcurrencyTest {

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    @Mock
    private InventoryReservationRepository reservationRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository transactionRepository;

    private UnitPoolSkipLockedAllocator allocator;
    private InventoryReservationService service;

    private final String SKU = "FLASH-SKU-999";
    private final int INITIAL_STOCK = 50;
    private final int CONCURRENT_REQUESTS = 100;

    private List<InventoryReservationUnit> pool;

    @BeforeEach
    void setUp() {
        pool = Collections.synchronizedList(new ArrayList<>());
        for (long i = 1; i <= INITIAL_STOCK; i++) {
            InventoryReservationUnit u = new InventoryReservationUnit(SKU);
            u.setId(i);
            pool.add(u);
        }

        allocator = new UnitPoolSkipLockedAllocator(unitRepository, inventoryRepository);
        service = new InventoryReservationService(
                unitRepository,
                reservationRepository,
                inventoryRepository,
                transactionRepository,
                null,
                null,
                null,
                null,
                null,
                allocator
        );
    }

    @Test
    @DisplayName("Flash-sale concurrent reserves ensure zero overselling and zero deadlocks")
    void testFlashSaleConcurrentReserves() throws InterruptedException {
        lenient().when(reservationRepository.findById(anyString())).thenReturn(Optional.empty());

        lenient().when(unitRepository.countUnitsByStatusGrouped(eq(SKU)))
                .thenAnswer(invocation -> {
                    synchronized (pool) {
                        long available = 0;
                        long reserved = 0;
                        for (InventoryReservationUnit u : pool) {
                            if (InventoryReservationUnit.STATUS_AVAILABLE.equals(u.getStatus())) available++;
                            else if (InventoryReservationUnit.STATUS_RESERVED.equals(u.getStatus())) reserved++;
                        }
                        List<Object[]> res = new ArrayList<>();
                        res.add(new Object[]{InventoryReservationUnit.STATUS_AVAILABLE, available});
                        res.add(new Object[]{InventoryReservationUnit.STATUS_RESERVED, reserved});
                        return res;
                    }
                });

        lenient().when(unitRepository.findBySkuAndStatus(eq(SKU), eq(InventoryReservationUnit.STATUS_AVAILABLE)))
                .thenAnswer(invocation -> {
                    synchronized (pool) {
                        for (InventoryReservationUnit u : pool) {
                            if (InventoryReservationUnit.STATUS_AVAILABLE.equals(u.getStatus())) {
                                u.setStatus("LOCKED_IN_TX");
                                return List.of(u);
                            }
                        }
                    }
                    return List.of();
                });

        lenient().when(inventoryRepository.findBySku(SKU)).thenReturn(Optional.of(new InventoryItem(SKU, INITIAL_STOCK, 5, "Warehouse-A")));

        ExecutorService executor = Executors.newFixedThreadPool(20);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(CONCURRENT_REQUESTS);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger failureCount = new AtomicInteger(0);
        List<Long> latenciesMs = Collections.synchronizedList(new ArrayList<>());

        long startTime = System.currentTimeMillis();

        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            executor.submit(() -> {
                try {
                    startLatch.await();
                    long reqStart = System.currentTimeMillis();
                    service.reserveStock(SKU, 1, UUID.randomUUID().toString(), 60);
                    latenciesMs.add(System.currentTimeMillis() - reqStart);
                    successCount.incrementAndGet();
                } catch (IllegalArgumentException ex) {
                    failureCount.incrementAndGet();
                } catch (Exception ex) {
                    fail("Unexpected deadlock or exception: " + ex.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        long totalTimeMs = System.currentTimeMillis() - startTime;
        double throughputRps = (double) CONCURRENT_REQUESTS / (totalTimeMs / 1000.0);

        Collections.sort(latenciesMs);
        long p99Ms = !latenciesMs.isEmpty() ? latenciesMs.get((int) (latenciesMs.size() * 0.99)) : 0;

        System.out.printf("Flash-sale Benchmark Results: Requests=%d, Success=%d, Failures=%d, Time=%dms, Throughput=%.2f req/s, P99=%dms%n",
                CONCURRENT_REQUESTS, successCount.get(), failureCount.get(), totalTimeMs, throughputRps, p99Ms);

        assertEquals(INITIAL_STOCK, successCount.get(), "Exactly " + INITIAL_STOCK + " units must be reserved");
        assertEquals(CONCURRENT_REQUESTS - INITIAL_STOCK, failureCount.get(), "Remaining requests must fail with insufficient stock");
    }
}
