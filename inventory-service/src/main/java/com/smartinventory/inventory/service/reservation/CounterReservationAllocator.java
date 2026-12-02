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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Component
public class CounterReservationAllocator implements ReservationAllocator {

    private static final Logger log = LoggerFactory.getLogger(CounterReservationAllocator.class);
    public static final String STRATEGY_NAME = "COUNTER";

    private final InventoryRepository inventoryRepository;
    private final InventoryReservationRepository reservationRepository;

    public CounterReservationAllocator(
            InventoryRepository inventoryRepository,
            InventoryReservationRepository reservationRepository) {
        this.inventoryRepository = inventoryRepository;
        this.reservationRepository = reservationRepository;
    }

    @Override
    public String strategyName() {
        return STRATEGY_NAME;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationResult allocate(String sku, int quantity, String reservationId, Instant expiresAt, String reservedByUser) {
        int updated = inventoryRepository.reserveCounterStockAtomic(sku, quantity);
        if (updated == 0) {
            log.warn("Insufficient stock available for counter reservation of SKU: {}. Requested: {}", sku, quantity);
            throw new IllegalArgumentException("Insufficient inventory available to reserve " + quantity + " units for SKU: " + sku);
        }

        return new ReservationResult(
                reservationId,
                sku,
                quantity,
                InventoryReservation.STATUS_PENDING_PAYMENT,
                expiresAt,
                "Stock successfully reserved with COUNTER allocation"
        );
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean release(String reservationId) {
        Optional<InventoryReservation> resOpt = reservationRepository.findById(reservationId);
        if (resOpt.isEmpty()) {
            return false;
        }

        InventoryReservation res = resOpt.get();
        if (InventoryReservation.STATUS_FAILED.equals(res.getStatus()) || InventoryReservation.STATUS_EXPIRED.equals(res.getStatus())) {
            return true;
        }

        int updated = inventoryRepository.releaseCounterStockAtomic(res.getSku(), res.getQuantity());
        log.info("Released counter reservation {} for SKU {} (rows updated: {})", reservationId, res.getSku(), updated);
        return true;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int claim(String reservationId) {
        Optional<InventoryReservation> resOpt = reservationRepository.findById(reservationId);
        if (resOpt.isEmpty()) {
            return -1;
        }

        InventoryReservation res = resOpt.get();
        if (InventoryReservation.STATUS_COMPLETED.equals(res.getStatus())) {
            return 0;
        }

        inventoryRepository.claimCounterStockAtomic(res.getSku(), res.getQuantity());
        log.info("Claimed counter reservation {} for SKU {}", reservationId, res.getSku());
        return res.getQuantity();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int expire(Instant now) {
        List<InventoryReservation> expired = reservationRepository.findByStatusAndExpiresAtBefore(
                InventoryReservation.STATUS_PENDING_PAYMENT,
                now
        );

        int count = 0;
        for (InventoryReservation res : expired) {
            if (STRATEGY_NAME.equals(res.getAllocationStrategy())) {
                release(res.getReservationId());
                res.markExpired();
                reservationRepository.save(res);
                count++;
            }
        }
        return count;
    }
}
