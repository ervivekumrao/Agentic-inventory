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

import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Component
public class PoolTrimmer {

    private static final Logger log = LoggerFactory.getLogger(PoolTrimmer.class);
    private final InventoryReservationUnitRepository unitRepository;

    public PoolTrimmer(InventoryReservationUnitRepository unitRepository) {
        this.unitRepository = unitRepository;
    }

    @Transactional
    public void trimTo(String sku, long maxAvailable) {
        long effectiveMax = Math.max(0, maxAvailable);
        long currentAvailable = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE);
        long remainingSurplus = currentAvailable - effectiveMax;
        if (remainingSurplus <= 0) {
            return;
        }

        log.info("Trimming {} surplus AVAILABLE reservation units for SKU {}", remainingSurplus, sku);
        while (remainingSurplus > 0) {
            int batchSize = (int) Math.min(500, remainingSurplus);
            List<InventoryReservationUnit> unitsToDelete = unitRepository.findTop500BySkuAndStatusOrderByIdAsc(
                    sku,
                    InventoryReservationUnit.STATUS_AVAILABLE,
                    PageRequest.of(0, batchSize)
            );
            if (unitsToDelete.isEmpty()) {
                break;
            }
            List<Long> ids = unitsToDelete.stream()
                    .map(InventoryReservationUnit::getId)
                    .toList();
            int deleted = unitRepository.deleteAvailableByIds(ids);
            if (deleted == 0) {
                break;
            }
            remainingSurplus -= deleted;
        }
    }
}
