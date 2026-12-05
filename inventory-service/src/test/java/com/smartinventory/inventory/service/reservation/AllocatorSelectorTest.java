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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AllocatorSelectorTest {

    private ReservationAllocator unitPoolAllocator;
    private AllocatorSelector selector;

    @BeforeEach
    void setUp() {
        unitPoolAllocator = mock(ReservationAllocator.class);
        when(unitPoolAllocator.strategyName()).thenReturn(UnitPoolSkipLockedAllocator.STRATEGY_NAME);
        selector = new AllocatorSelector(List.of(unitPoolAllocator), null, new ReservationProperties());
    }

    @Test
    @DisplayName("getAllocator returns unit-pool allocator only for explicit UNIT_POOL_SKIP_LOCKED strategy")
    void getAllocator_explicitDefault_returnsAllocator() {
        assertSame(unitPoolAllocator, selector.getAllocator(UnitPoolSkipLockedAllocator.STRATEGY_NAME));
        assertSame(unitPoolAllocator, selector.selectDefaultAllocator());
    }

    @Test
    @DisplayName("getAllocator throws IllegalStateException for COUNTER, unknown, or null strategy")
    void getAllocator_unknownOrNull_throwsIllegalStateException() {
        IllegalStateException counterEx = assertThrows(
                IllegalStateException.class,
                () -> selector.getAllocator("COUNTER")
        );
        assertEquals("Unknown allocation strategy: COUNTER", counterEx.getMessage());

        IllegalStateException unknownEx = assertThrows(
                IllegalStateException.class,
                () -> selector.getAllocator("UNKNOWN_STRATEGY")
        );
        assertEquals("Unknown allocation strategy: UNKNOWN_STRATEGY", unknownEx.getMessage());

        IllegalStateException nullEx = assertThrows(
                IllegalStateException.class,
                () -> selector.getAllocator(null)
        );
        assertEquals("Unknown allocation strategy: null", nullEx.getMessage());
    }
}
