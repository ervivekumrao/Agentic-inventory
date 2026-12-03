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
import com.smartinventory.inventory.db.DbCapabilityProbe;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class AllocatorSelector {

    private final Map<String, ReservationAllocator> allocators = new HashMap<>();
    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;
    private volatile ReservationAllocator cachedDefaultAllocator;

    @Autowired
    public AllocatorSelector(
            List<ReservationAllocator> allocatorList,
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties) {
        if (allocatorList != null) {
            for (ReservationAllocator allocator : allocatorList) {
                allocators.put(allocator.strategyName(), allocator);
            }
        }
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
    }

    public ReservationAllocator selectDefaultAllocator() {
        if (cachedDefaultAllocator != null) {
            return cachedDefaultAllocator;
        }
        synchronized (this) {
            if (cachedDefaultAllocator != null) {
                return cachedDefaultAllocator;
            }
            String effectiveStrategy = reservationProperties != null
                    ? reservationProperties.resolveEffectiveStrategy(capabilityProbe != null ? capabilityProbe.probeCapabilities() : null)
                    : UnitPoolSkipLockedAllocator.STRATEGY_NAME;
            cachedDefaultAllocator = getAllocator(effectiveStrategy);
            return cachedDefaultAllocator;
        }
    }

    public java.util.Collection<ReservationAllocator> allAllocators() {
        return allocators.values();
    }

    public ReservationAllocator getAllocator(String strategyName) {
        if (strategyName != null && allocators.containsKey(strategyName)) {
            return allocators.get(strategyName);
        }
        ReservationAllocator defaultAlloc = allocators.get(UnitPoolSkipLockedAllocator.STRATEGY_NAME);
        if (defaultAlloc != null) {
            return defaultAlloc;
        }
        throw new IllegalStateException("No ReservationAllocator registered for strategy: " + strategyName);
    }
}
