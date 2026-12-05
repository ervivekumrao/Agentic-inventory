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

import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.ReservationUnitLockDao;
import com.smartinventory.inventory.service.InventoryReservationService.ReservationResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UnitPoolSkipLockedAllocatorTest {

    private static final String SKU = "ORACLE-SHORT-SKU";

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private ReservationUnitLockDao lockDao;

    @Mock
    private DbCapabilityProbe capabilityProbe;

    private UnitPoolSkipLockedAllocator allocator;

    @BeforeEach
    void setUp() {
        DbCapabilities oracleCaps = new DbCapabilities(
                "Oracle",
                DatabaseType.ORACLE,
                23,
                0,
                true,
                DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
                DbCapabilities.DbMaturity.EXPERIMENTAL,
                "executed"
        );
        when(capabilityProbe.probeCapabilities()).thenReturn(oracleCaps);

        allocator = new UnitPoolSkipLockedAllocator(
                unitRepository,
                inventoryRepository,
                lockDao,
                capabilityProbe,
                new ReservationProperties()
        );
    }

    private InventoryReservationUnit unitWithId(long id) {
        InventoryReservationUnit unit = new InventoryReservationUnit(SKU);
        unit.setId(id);
        return unit;
    }

    @Test
    @DisplayName("Tolerates short DAO results by retrying up to 3 attempts and accumulating distinct units")
    void allocate_retriesOnShortResultsAndSucceeds() {
        InventoryReservationUnit u1 = unitWithId(1L);
        InventoryReservationUnit u2 = unitWithId(2L);
        InventoryReservationUnit u3 = unitWithId(3L);

        when(lockDao.lockAvailableUnits(SKU, 3, DatabaseType.ORACLE))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1, u2))
                .thenReturn(List.of(u3));

        ReservationResult result = allocator.allocate(SKU, 3, "RES-SHORT-OK", Instant.now().plusSeconds(300), "buyer");

        assertEquals(3, result.quantityReserved());
        verify(lockDao, times(3)).lockAvailableUnits(SKU, 3, DatabaseType.ORACLE);
        verify(inventoryRepository, never()).findBySkuForUpdate(anyString());
        verify(unitRepository).saveAll(argThat(iterable -> {
            int count = 0;
            for (InventoryReservationUnit ignored : iterable) {
                count++;
            }
            return count == 3;
        }));
    }

    @Test
    @DisplayName("Refills once after 3 short retries and succeeds without overselling")
    void allocate_refillsOnceWhenRetriesRemainShort() {
        InventoryReservationUnit u1 = unitWithId(10L);
        InventoryReservationUnit u2 = unitWithId(11L);
        InventoryReservationUnit u3 = unitWithId(12L);

        when(lockDao.lockAvailableUnits(SKU, 3, DatabaseType.ORACLE))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1, u2, u3));

        InventoryItem masterItem = new InventoryItem(SKU, 5, 1, "WH-1");
        when(inventoryRepository.findBySku(SKU)).thenReturn(Optional.of(masterItem));
        when(inventoryRepository.findBySkuForUpdate(SKU)).thenReturn(Optional.of(masterItem));
        when(unitRepository.countUnitsByStatusGrouped(SKU)).thenReturn(List.of());

        ReservationResult result = allocator.allocate(SKU, 3, "RES-SHORT-REFILL", Instant.now().plusSeconds(300), "buyer");

        assertEquals(3, result.quantityReserved());
        verify(lockDao, times(4)).lockAvailableUnits(SKU, 3, DatabaseType.ORACLE);
        verify(inventoryRepository, times(1)).findBySkuForUpdate(SKU);
    }

    @Test
    @DisplayName("Throws insufficient stock without saving or overselling when still short after retries and single refill")
    void allocate_throwsWithoutSavingWhenStillShortAfterRetriesAndRefill() {
        InventoryReservationUnit u1 = unitWithId(20L);

        when(lockDao.lockAvailableUnits(SKU, 3, DatabaseType.ORACLE))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1))
                .thenReturn(List.of(u1));

        when(inventoryRepository.findBySku(SKU)).thenReturn(Optional.empty());

        IllegalArgumentException ex = assertThrows(
                IllegalArgumentException.class,
                () -> allocator.allocate(SKU, 3, "RES-SHORT-FAIL", Instant.now().plusSeconds(300), "buyer")
        );

        assertTrue(ex.getMessage().contains("Insufficient inventory"));
        verify(lockDao, times(4)).lockAvailableUnits(SKU, 3, DatabaseType.ORACLE);
        verify(unitRepository, never()).saveAll(any());
    }

    @Test
    @DisplayName("DB2 path confirms each claimed unit with conditional AVAILABLE update and skips stale rows")
    void allocate_db2_confirmsAvailableRowCountAndSkipsStaleRows() {
        DbCapabilities db2Caps = new DbCapabilities(
                "IBM DB2",
                DatabaseType.DB2,
                11,
                5,
                true,
                DbCapabilities.SkipLockedSyntax.DB2_SKIP_LOCKED_DATA,
                DbCapabilities.DbMaturity.EXPERIMENTAL,
                "executed"
        );
        when(capabilityProbe.probeCapabilities()).thenReturn(db2Caps);

        InventoryReservationUnit u1 = unitWithId(101L);
        InventoryReservationUnit u2 = unitWithId(102L);
        InventoryReservationUnit u3 = unitWithId(103L);

        when(lockDao.lockAvailableUnits(SKU, 2, DatabaseType.DB2))
                .thenReturn(List.of(u1, u2))
                .thenReturn(List.of(u3));
        when(lockDao.claimUnitIfAvailable(eq(101L), eq("RES-DB2"), any(), any())).thenReturn(false);
        when(lockDao.claimUnitIfAvailable(eq(102L), eq("RES-DB2"), any(), any())).thenReturn(true);
        when(lockDao.claimUnitIfAvailable(eq(103L), eq("RES-DB2"), any(), any())).thenReturn(true);

        ReservationResult result = allocator.allocate(SKU, 2, "RES-DB2", Instant.now().plusSeconds(300), "buyer");

        assertEquals(2, result.quantityReserved());
        verify(lockDao).claimUnitIfAvailable(eq(101L), eq("RES-DB2"), any(), any());
        verify(lockDao).claimUnitIfAvailable(eq(102L), eq("RES-DB2"), any(), any());
        verify(lockDao).claimUnitIfAvailable(eq(103L), eq("RES-DB2"), any(), any());
        verify(unitRepository, never()).saveAll(any());
    }
}
