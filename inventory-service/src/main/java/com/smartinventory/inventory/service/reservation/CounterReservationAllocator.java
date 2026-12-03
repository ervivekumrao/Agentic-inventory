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
    private final PoolTrimmer poolTrimmer;

    @org.springframework.beans.factory.annotation.Autowired
    public CounterReservationAllocator(
            InventoryRepository inventoryRepository,
            InventoryReservationRepository reservationRepository,
            @org.springframework.beans.factory.annotation.Autowired(required = false) PoolTrimmer poolTrimmer) {
        this.inventoryRepository = inventoryRepository;
        this.reservationRepository = reservationRepository;
        this.poolTrimmer = poolTrimmer;
    }

    public CounterReservationAllocator(
            InventoryRepository inventoryRepository,
            InventoryReservationRepository reservationRepository) {
        this(inventoryRepository, reservationRepository, null);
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

        if (poolTrimmer != null) {
            Optional<com.smartinventory.inventory.model.InventoryItem> itemOpt = inventoryRepository.findBySku(sku);
            if (itemOpt.isPresent()) {
                poolTrimmer.trimTo(sku, itemOpt.get().getQuantity());
            }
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
        return releaseWithStatus(reservationId, InventoryReservation.STATUS_FAILED);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean releaseWithStatus(String reservationId, String targetStatus) {
        Optional<InventoryReservation> resOpt = reservationRepository.findById(reservationId);
        if (resOpt.isEmpty()) {
            return false;
        }

        InventoryReservation res = resOpt.get();
        if (InventoryReservation.STATUS_FAILED.equals(res.getStatus()) || InventoryReservation.STATUS_EXPIRED.equals(res.getStatus())) {
            return true;
        }
        if (InventoryReservation.STATUS_COMPLETED.equals(res.getStatus())) {
            log.warn("Cannot release completed reservation: {}", reservationId);
            return false;
        }

        int headerUpdated = reservationRepository.updateStatusAtomic(reservationId, targetStatus, InventoryReservation.STATUS_PENDING_PAYMENT);
        if (headerUpdated == 0) {
            Optional<InventoryReservation> reRead = reservationRepository.findById(reservationId);
            if (reRead.isPresent() && (InventoryReservation.STATUS_FAILED.equals(reRead.get().getStatus()) || InventoryReservation.STATUS_EXPIRED.equals(reRead.get().getStatus()))) {
                return true;
            }
            return false;
        }

        res.setStatus(targetStatus);
        int updated = inventoryRepository.releaseCounterStockAtomic(res.getSku(), res.getQuantity());
        log.info("Released counter reservation {} for SKU {} with status {} (rows updated: {})", reservationId, res.getSku(), targetStatus, updated);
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
        if (!InventoryReservation.STATUS_PENDING_PAYMENT.equals(res.getStatus())) {
            log.warn("Cannot claim non-pending reservation {} (status: {})", reservationId, res.getStatus());
            return -1;
        }

        int headerUpdated = reservationRepository.updateStatusAtomic(reservationId, InventoryReservation.STATUS_COMPLETED, InventoryReservation.STATUS_PENDING_PAYMENT);
        if (headerUpdated == 0) {
            Optional<InventoryReservation> reRead = reservationRepository.findById(reservationId);
            if (reRead.isPresent() && InventoryReservation.STATUS_COMPLETED.equals(reRead.get().getStatus())) {
                return 0;
            }
            return -1;
        }

        int stockUpdated = inventoryRepository.claimCounterStockAtomic(res.getSku(), res.getQuantity());
        if (stockUpdated == 0) {
            log.error("Failed to claim counter stock for SKU {}: reserved quantity was less than requested {}", res.getSku(), res.getQuantity());
            throw new IllegalStateException("Failed to claim counter stock for SKU " + res.getSku() + ": reserved quantity was less than requested " + res.getQuantity());
        }

        log.info("Claimed counter reservation {} for SKU {}", reservationId, res.getSku());
        return res.getQuantity();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int expire(Instant now) {
        List<InventoryReservation> expired = reservationRepository.findTop500ByStatusAndExpiresAtBefore(
                InventoryReservation.STATUS_PENDING_PAYMENT,
                now
        );

        int count = 0;
        for (InventoryReservation res : expired) {
            if (STRATEGY_NAME.equals(res.getAllocationStrategy())) {
                boolean released = releaseWithStatus(res.getReservationId(), InventoryReservation.STATUS_EXPIRED);
                if (released) {
                    count++;
                }
            }
        }
        return count;
    }
}
