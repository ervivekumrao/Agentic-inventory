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

package com.smartinventory.inventory.warmup;

import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WarmupRunnerTest {

    @Mock
    private InventoryReservationService reservationService;

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private InventoryReservationUnitRepository unitRepository;

    @Mock
    private PlatformTransactionManager transactionManager;

    @Mock
    private TransactionStatus transactionStatus;

    @Test
    @DisplayName("Should execute in-process JIT warm-up loops safely")
    void warmupRunner_ExecutesAndRollsBack() {
        when(transactionManager.getTransaction(any())).thenReturn(transactionStatus);

        WarmupRunner runner = new WarmupRunner(reservationService, inventoryRepository, unitRepository, transactionManager);
        assertDoesNotThrow(() -> runner.run(null));

        assertFalse(WarmupContext.isWarmupActive(), "WarmupContext must be cleared after execution");
    }
}
