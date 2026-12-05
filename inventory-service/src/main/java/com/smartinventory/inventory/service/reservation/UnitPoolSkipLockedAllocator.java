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

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.ReservationUnitLockDao;
import com.smartinventory.inventory.service.InventoryReservationService.ReservationResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.smartinventory.inventory.config.ReservationProperties;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.locks.ReentrantLock;

@Component
public class UnitPoolSkipLockedAllocator implements ReservationAllocator {

    private static final Logger log = LoggerFactory.getLogger(UnitPoolSkipLockedAllocator.class);
    public static final String STRATEGY_NAME = "UNIT_POOL_SKIP_LOCKED";
    private static final int MAX_LOCK_ATTEMPTS = 3;
    private static final int MAX_CONTENTION_RETRIES = 25;
    private static final int BACKOFF_MIN_MS = 5;
    private static final int BACKOFF_MAX_MS = 20;

    private final InventoryReservationUnitRepository unitRepository;
    private final InventoryRepository inventoryRepository;
    private final ReservationUnitLockDao lockDao;
    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;

    private final ConcurrentHashMap<String, ReentrantLock> skuRefillLocks = new ConcurrentHashMap<>();

    @Autowired
    public UnitPoolSkipLockedAllocator(
            InventoryReservationUnitRepository unitRepository,
            InventoryRepository inventoryRepository,
            @Autowired(required = false) ReservationUnitLockDao lockDao,
            @Autowired(required = false) DbCapabilityProbe capabilityProbe,
            @Autowired(required = false) ReservationProperties reservationProperties) {
        this.unitRepository = unitRepository;
        this.inventoryRepository = inventoryRepository;
        this.lockDao = lockDao;
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
    }

    public UnitPoolSkipLockedAllocator(
            InventoryReservationUnitRepository unitRepository,
            InventoryRepository inventoryRepository) {
        this(unitRepository, inventoryRepository, null, null, null);
    }

    @Override
    public String strategyName() {
        return STRATEGY_NAME;
    }

    private DatabaseType resolveDialectType() {
        if (capabilityProbe != null) {
            DbCapabilities caps = capabilityProbe.probeCapabilities();
            if (caps != null) {
                return caps.dialectType();
            }
        }
        return null;
    }

    private List<InventoryReservationUnit> fetchAvailableUnits(String sku, int quantity) {
        if (lockDao != null && capabilityProbe != null) {
            DbCapabilities caps = capabilityProbe.probeCapabilities();
            DatabaseType dbType = caps.dialectType();
            return lockDao.lockAvailableUnits(sku, quantity, dbType);
        }
        return unitRepository.findBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE)
                .stream()
                .limit(quantity)
                .toList();
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationResult allocate(String sku, int quantity, String reservationId, Instant expiresAt, String reservedByUser) {
        DatabaseType dbType = resolveDialectType();
        boolean requireConditionalClaim = (dbType == DatabaseType.DB2 && lockDao != null);
        Instant claimTimestamp = Instant.now();
        List<InventoryReservationUnit> lockedUnits = new ArrayList<>(Math.max(quantity, 1));

        for (int attempt = 1; attempt <= MAX_LOCK_ATTEMPTS; attempt++) {
            List<InventoryReservationUnit> batch = fetchAvailableUnits(sku, quantity);
            mergeUnique(lockedUnits, batch, quantity, requireConditionalClaim, reservationId, claimTimestamp, expiresAt);
            if (lockedUnits.size() >= quantity) {
                break;
            }
            if (attempt < MAX_LOCK_ATTEMPTS) {
                sleepJitteredBackoff();
            }
        }

        if (lockedUnits.size() < quantity) {
            replenishPoolFromMasterLedger(sku, quantity - lockedUnits.size());
            List<InventoryReservationUnit> refillBatch = fetchAvailableUnits(sku, quantity);
            mergeUnique(lockedUnits, refillBatch, quantity, requireConditionalClaim, reservationId, claimTimestamp, expiresAt);
        }

        if (lockedUnits.size() < quantity) {
            int extraAttempts = 0;
            while (lockedUnits.size() < quantity && extraAttempts < MAX_CONTENTION_RETRIES
                    && unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE) > 0) {
                extraAttempts++;
                sleepJitteredBackoff();
                List<InventoryReservationUnit> retryBatch = fetchAvailableUnits(sku, quantity - lockedUnits.size());
                mergeUnique(lockedUnits, retryBatch, quantity, requireConditionalClaim, reservationId, claimTimestamp, expiresAt);
            }
        }

        if (lockedUnits.size() < quantity) {
            log.warn("Insufficient stock available in reservation pool for SKU: {}. Requested: {}, Available: {}",
                    sku, quantity, lockedUnits.size());
            throw new IllegalArgumentException("Insufficient inventory available to reserve " + quantity + " units for SKU: " + sku);
        }

        if (!requireConditionalClaim) {
            for (InventoryReservationUnit unit : lockedUnits) {
                unit.reserve(reservationId, expiresAt);
            }
            unitRepository.saveAll(lockedUnits);
        }

        return new ReservationResult(
                reservationId,
                sku,
                lockedUnits.size(),
                InventoryReservation.STATUS_PENDING_PAYMENT,
                expiresAt,
                "Stock successfully reserved with non-blocking SKIP LOCKED"
        );
    }

    private void mergeUnique(
            List<InventoryReservationUnit> target,
            List<InventoryReservationUnit> incoming,
            int maxNeeded,
            boolean requireConditionalClaim,
            String reservationId,
            Instant claimTimestamp,
            Instant expiresAt
    ) {
        if (incoming == null || incoming.isEmpty() || target.size() >= maxNeeded) {
            return;
        }
        Set<Long> seenIds = new HashSet<>();
        for (InventoryReservationUnit existing : target) {
            if (existing.getId() != null) {
                seenIds.add(existing.getId());
            }
        }
        for (InventoryReservationUnit candidate : incoming) {
            if (candidate == null) {
                continue;
            }
            if (candidate.getId() != null) {
                if (!seenIds.contains(candidate.getId())) {
                    if (requireConditionalClaim) {
                        if (!lockDao.claimUnitIfAvailable(candidate.getId(), reservationId, claimTimestamp, expiresAt)) {
                            log.debug("Conditional claim skipped unit {} for reservation {}: row no longer AVAILABLE",
                                    candidate.getId(), reservationId);
                            continue;
                        }
                        candidate.reserve(reservationId, expiresAt);
                    }
                    seenIds.add(candidate.getId());
                    target.add(candidate);
                }
            } else if (!containsByIdentity(target, candidate)) {
                target.add(candidate);
            }
            if (target.size() >= maxNeeded) {
                break;
            }
        }
    }

    private boolean containsByIdentity(List<InventoryReservationUnit> list, InventoryReservationUnit candidate) {
        for (InventoryReservationUnit existing : list) {
            if (existing == candidate) {
                return true;
            }
        }
        return false;
    }

    protected void sleepJitteredBackoff() {
        long delayMs = ThreadLocalRandom.current().nextLong(BACKOFF_MIN_MS, BACKOFF_MAX_MS + 1L);
        try {
            Thread.sleep(delayMs);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean release(String reservationId) {
        int count = unitRepository.releaseReservedUnitsAtomic(reservationId);
        if (count > 0) {
            log.info("Released {} reserved units back to available pool for reservationId: {}", count, reservationId);
            return true;
        }

        List<InventoryReservationUnit> units = unitRepository.findByReservationId(reservationId);
        if (units.isEmpty()) {
            return false;
        }

        int unitCount = 0;
        for (InventoryReservationUnit unit : units) {
            if (InventoryReservationUnit.STATUS_RESERVED.equals(unit.getStatus())) {
                unit.release();
                unitCount++;
            }
        }

        if (unitCount > 0) {
            unitRepository.saveAll(units);
            log.info("Released {} reserved units back to available pool for reservationId: {}", unitCount, reservationId);
            return true;
        }
        return false;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int claim(String reservationId) {
        int count = unitRepository.claimReservedUnitsAtomic(reservationId);
        if (count > 0) {
            log.info("Claimed {} reserved units for reservationId: {}", count, reservationId);
            return count;
        }

        List<InventoryReservationUnit> units = unitRepository.findByReservationId(reservationId);
        if (units.isEmpty()) {
            return -1;
        }

        int unitCount = 0;
        for (InventoryReservationUnit unit : units) {
            if (InventoryReservationUnit.STATUS_RESERVED.equals(unit.getStatus())) {
                unit.claim();
                unitCount++;
            }
        }

        if (unitCount == 0) {
            boolean allClaimed = units.stream().allMatch(u -> InventoryReservationUnit.STATUS_CLAIMED.equals(u.getStatus()));
            return allClaimed ? 0 : -1;
        }

        unitRepository.saveAll(units);
        return unitCount;
    }

    @Override
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public int expire(Instant now) {
        List<InventoryReservationUnit> expiredUnits = unitRepository.findByStatusAndExpiresAtBefore(
                InventoryReservationUnit.STATUS_RESERVED,
                now
        );

        if (!expiredUnits.isEmpty()) {
            for (InventoryReservationUnit unit : expiredUnits) {
                unit.release();
            }
            unitRepository.saveAll(expiredUnits);
            log.info("Auto-reaper reclaimed {} expired reservation units back to pool", expiredUnits.size());
            return expiredUnits.size();
        }
        return 0;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void replenishPoolFromMasterLedger(String sku, int minimumNeeded) {
        ReentrantLock lock = skuRefillLocks.computeIfAbsent(sku, k -> new ReentrantLock());
        if (!lock.tryLock()) {
            log.debug("Replenishment lock skipped for SKU {}: another thread is currently refilling", sku);
            return;
        }
        try {
            Optional<InventoryItem> checkItem = inventoryRepository.findBySku(sku);
            if (checkItem.isEmpty() || checkItem.get().getQuantity() <= 0) {
                return;
            }

            InventoryItem item = inventoryRepository.findBySkuForUpdate(sku).orElse(null);
            if (item == null) {
                return;
            }

            long currentAvailable = 0;
            long currentReserved = 0;
            List<Object[]> groupedCounts = unitRepository.countUnitsByStatusGrouped(sku);
            for (Object[] row : groupedCounts) {
                String status = (String) row[0];
                long count = ((Number) row[1]).longValue();
                if (InventoryReservationUnit.STATUS_AVAILABLE.equals(status)) {
                    currentAvailable = count;
                } else if (InventoryReservationUnit.STATUS_RESERVED.equals(status)) {
                    currentReserved = count;
                }
            }

            long activeUnits = currentAvailable + currentReserved;
            long unpooledStock = item.getQuantity() - activeUnits;
            if (unpooledStock <= 0) {
                return;
            }

            int targetPoolSize = 500;
            if (reservationProperties != null) {
                targetPoolSize = (reservationProperties.getHotSkus() != null && reservationProperties.getHotSkus().contains(sku))
                        ? reservationProperties.getHotPoolSize()
                        : reservationProperties.getPoolSize();
            }

            long unitsToCreate = Math.min(unpooledStock, Math.max(minimumNeeded, targetPoolSize - currentAvailable));
            if (unitsToCreate > 0) {
                List<InventoryReservationUnit> newUnits = new ArrayList<>();
                for (int i = 0; i < unitsToCreate; i++) {
                    newUnits.add(new InventoryReservationUnit(sku));
                }
                unitRepository.saveAll(newUnits);
                log.info("Replenished reservation pool for SKU: {} with {} new units", sku, unitsToCreate);
            }
        } catch (org.springframework.dao.PessimisticLockingFailureException | org.springframework.dao.QueryTimeoutException e) {
            log.debug("Replenishment contention for SKU {}: {}", sku, e.getMessage());
        } finally {
            lock.unlock();
        }
    }
}
