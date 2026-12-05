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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * R4-6: Startup guard ensuring no non-terminal legacy COUNTER reservations remain
 * before the service accepts or modifies reservations under strict SKIP LOCKED (ADR 0027).
 */
@Component
public class LegacyCounterReservationGuard implements InitializingBean {

    private static final Logger log = LoggerFactory.getLogger(LegacyCounterReservationGuard.class);
    public static final String LEGACY_COUNTER_STRATEGY = "COUNTER";
    public static final List<String> TERMINAL_STATUSES = List.of(
            InventoryReservation.STATUS_COMPLETED,
            InventoryReservation.STATUS_FAILED,
            InventoryReservation.STATUS_EXPIRED
    );

    private final InventoryReservationRepository reservationRepository;

    @Autowired
    public LegacyCounterReservationGuard(InventoryReservationRepository reservationRepository) {
        this.reservationRepository = reservationRepository;
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        if (reservationRepository == null) {
            return;
        }
        long pendingCounterCount = reservationRepository.countNonTerminalByAllocationStrategy(
                LEGACY_COUNTER_STRATEGY,
                TERMINAL_STATUSES
        );
        if (pendingCounterCount > 0) {
            throw new IllegalStateException(
                    "Drain or expire " + pendingCounterCount + " COUNTER reservations before upgrading."
            );
        }
        log.debug("Verified 0 non-terminal legacy COUNTER reservations at startup.");
    }
}
