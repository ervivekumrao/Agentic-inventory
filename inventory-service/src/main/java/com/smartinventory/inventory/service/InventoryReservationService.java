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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.kafka.EventPublisher;
import com.smartinventory.inventory.kafka.StockUpdateEvent;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.reservation.AllocatorSelector;
import com.smartinventory.inventory.service.reservation.ReservationAllocator;
import com.smartinventory.inventory.service.reservation.UnitPoolSkipLockedAllocator;
import com.smartinventory.inventory.warmup.WarmupContext;
import io.micrometer.core.instrument.MeterRegistry;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * High-Scale Inventory Reservation Service implementing a bounded unit-pool
 * non-blocking locking architecture (FOR UPDATE SKIP LOCKED).
 *
 * LOCK HIERARCHY / ORDER:
 * 1. Unit Pool / Counter Allocator
 * 2. Inventory Reservation Header
 * 3. Master Inventory Item
 *
 * Delegates strategy-specific allocation to {@link ReservationAllocator}.
 */
@Service
public class InventoryReservationService {

    private static final Logger log = LoggerFactory.getLogger(InventoryReservationService.class);
    public static final int DEFAULT_MAX_POOL_SIZE = 500;
    public static final int DEFAULT_TTL_SECONDS = 600; // 10 minutes
    public static final int MAX_TTL_SECONDS = 900; // 15 minutes max
    public static final int MAX_RESERVATION_QUANTITY = 50;

    private final InventoryReservationUnitRepository unitRepository;
    private final InventoryReservationRepository reservationRepository;
    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository transactionRepository;
    private final EventPublisher eventPublisher;
    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final UnitPoolSkipLockedAllocator unitPoolSkipLockedAllocator;
    private final AllocatorSelector allocatorSelector;
    private final ReservationProperties reservationProperties;
    private final org.springframework.transaction.support.TransactionTemplate transactionTemplate;

    @Value("${inventory.reservation.kill-switch:false}")
    private boolean killSwitch = false;

    @Value("${inventory.reservation.topup-enabled:false}")
    private boolean topupEnabled = false;

    @Autowired
    public InventoryReservationService(
            InventoryReservationUnitRepository unitRepository,
            InventoryReservationRepository reservationRepository,
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            EventPublisher eventPublisher,
            @Autowired(required = false) OutboxEventRepository outboxEventRepository,
            @Autowired(required = false) ObjectMapper objectMapper,
            @Autowired(required = false) MeterRegistry meterRegistry,
            @Autowired(required = false) AllocatorSelector allocatorSelector,
            @Autowired(required = false) UnitPoolSkipLockedAllocator unitPoolSkipLockedAllocator,
            @Autowired(required = false) ReservationProperties reservationProperties,
            @Autowired(required = false) org.springframework.transaction.PlatformTransactionManager transactionManager) {
        this.unitRepository = unitRepository;
        this.reservationRepository = reservationRepository;
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.eventPublisher = eventPublisher;
        this.outboxEventRepository = outboxEventRepository;
        this.reservationProperties = reservationProperties;
        this.transactionTemplate = transactionManager != null ? new org.springframework.transaction.support.TransactionTemplate(transactionManager) : null;
        ObjectMapper om = objectMapper != null ? objectMapper.copy() : new ObjectMapper();
        om.registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());
        this.objectMapper = om;
        this.meterRegistry = meterRegistry;

        this.unitPoolSkipLockedAllocator = unitPoolSkipLockedAllocator != null
                ? unitPoolSkipLockedAllocator
                : new UnitPoolSkipLockedAllocator(unitRepository, inventoryRepository, null, null, reservationProperties);

        this.allocatorSelector = allocatorSelector != null
                ? allocatorSelector
                : new AllocatorSelector(List.of(this.unitPoolSkipLockedAllocator), null, null);
    }

    public InventoryReservationService(
            InventoryReservationUnitRepository unitRepository,
            InventoryReservationRepository reservationRepository,
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            EventPublisher eventPublisher,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry,
            AllocatorSelector allocatorSelector,
            UnitPoolSkipLockedAllocator unitPoolSkipLockedAllocator) {
        this(unitRepository, reservationRepository, inventoryRepository, transactionRepository, eventPublisher, outboxEventRepository, objectMapper, meterRegistry, allocatorSelector, unitPoolSkipLockedAllocator, null, null);
    }

    public InventoryReservationService(
            InventoryReservationUnitRepository unitRepository,
            InventoryReservationRepository reservationRepository,
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            EventPublisher eventPublisher,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry) {
        this(unitRepository, reservationRepository, inventoryRepository, transactionRepository, eventPublisher, outboxEventRepository, objectMapper, meterRegistry, null, null, null, null);
    }

    public InventoryReservationService(
            InventoryReservationUnitRepository unitRepository,
            InventoryReservationRepository reservationRepository,
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            EventPublisher eventPublisher,
            OutboxEventRepository outboxEventRepository,
            ObjectMapper objectMapper) {
        this(unitRepository, reservationRepository, inventoryRepository, transactionRepository, eventPublisher, outboxEventRepository, objectMapper, null, null, null, null, null);
    }

    public InventoryReservationService(
            InventoryReservationUnitRepository unitRepository,
            InventoryReservationRepository reservationRepository,
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            EventPublisher eventPublisher) {
        this(unitRepository, reservationRepository, inventoryRepository, transactionRepository, eventPublisher, null, null, null, null, null, null, null);
    }

    private void recordCounter(String metricName, String... tags) {
        if (WarmupContext.isWarmupActive()) {
            return;
        }
        if (meterRegistry != null) {
            try {
                meterRegistry.counter(metricName, tags).increment();
            } catch (Exception ignored) {}
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationResult reserveStock(String sku, int quantity, String clientReservationId, Integer ttlSeconds) {
        return reserveStock(sku, quantity, clientReservationId, ttlSeconds, null);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public ReservationResult reserveStock(String sku, int quantity, String clientReservationId, Integer ttlSeconds, String reservedByUser) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Reservation quantity must be strictly positive");
        }
        if (quantity > MAX_RESERVATION_QUANTITY) {
            throw new IllegalArgumentException("Reservation quantity exceeds maximum limit of " + MAX_RESERVATION_QUANTITY);
        }

        String reservationId = (clientReservationId != null && !clientReservationId.isBlank())
                ? clientReservationId.trim()
                : UUID.randomUUID().toString();

        // 1. Authoritative Header Check: if reservation exists, enforce idempotency or conflict
        Optional<InventoryReservation> existingHeader = reservationRepository.findById(reservationId);
        if (existingHeader.isPresent()) {
            InventoryReservation res = existingHeader.get();
            if (!res.getSku().equalsIgnoreCase(sku) || res.getQuantity() != quantity) {
                log.warn("Reservation ID {} reused with conflicting SKU/quantity: original={}:{}, requested={}:{}",
                        reservationId, res.getSku(), res.getQuantity(), sku, quantity);
                throw new IllegalStateException("Reservation ID " + reservationId + " already exists with conflicting parameters");
            }
            log.info("Idempotent reservation replay detected for reservationId: {}, status: {}", reservationId, res.getStatus());
            recordCounter("inventory.reservation.requests", "status", "REPLAYED", "sku", res.getSku());
            return new ReservationResult(
                    reservationId,
                    res.getSku(),
                    res.getQuantity(),
                    res.getStatus(),
                    res.getExpiresAt(),
                    "Idempotent reservation retrieved"
            );
        }

        int ttl = (ttlSeconds != null && ttlSeconds > 0) ? Math.min(ttlSeconds, MAX_TTL_SECONDS) : DEFAULT_TTL_SECONDS;
        Instant expiresAt = Instant.now().plusSeconds(ttl);

        ReservationAllocator allocator = killSwitch
                ? allocatorSelector.getAllocator("COUNTER")
                : allocatorSelector.selectDefaultAllocator();

        ReservationResult result;
        try {
            result = allocator.allocate(sku, quantity, reservationId, expiresAt, reservedByUser);
        } catch (IllegalArgumentException e) {
            recordCounter("inventory.reservation.requests", "status", "INSUFFICIENT_STOCK", "sku", sku);
            throw e;
        }

        InventoryReservation header = new InventoryReservation(reservationId, sku, quantity, expiresAt);
        header.setAllocationStrategy(allocator.strategyName());
        if (reservedByUser != null && !reservedByUser.isBlank()) {
            header.setReservedByUser(reservedByUser);
        }
        reservationRepository.save(header);

        log.info("Successfully reserved {} units for SKU: {} with reservationId: {} expiring at: {}",
                quantity, sku, reservationId, expiresAt);
        recordCounter("inventory.reservation.requests", "status", "SUCCESS", "sku", sku);

        return result;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean claimReservation(String reservationId) {
        return claimReservation(reservationId, null, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean claimReservation(String reservationId, String currentUser, boolean isAdminOrManager) {
        Optional<InventoryReservation> headerOpt = reservationRepository.findById(reservationId);
        if (headerOpt.isPresent()) {
            InventoryReservation header = headerOpt.get();
            if (header.getReservedByUser() != null && !header.getReservedByUser().isBlank() && !isAdminOrManager) {
                if (currentUser == null || !header.getReservedByUser().equalsIgnoreCase(currentUser)) {
                    log.warn("Unauthorized attempt by user '{}' to claim reservation '{}' owned by '{}'",
                            currentUser, reservationId, header.getReservedByUser());
                    throw new SecurityException("User not authorized to claim reservation: " + reservationId);
                }
            }
            if (InventoryReservation.STATUS_COMPLETED.equals(header.getStatus())) {
                log.info("Reservation {} already claimed. Idempotent success returned.", reservationId);
                recordCounter("inventory.reservation.claims", "status", "ALREADY_CLAIMED");
                return true;
            }
        }

        String strategyName = headerOpt.isPresent() && headerOpt.get().getAllocationStrategy() != null
                ? headerOpt.get().getAllocationStrategy()
                : UnitPoolSkipLockedAllocator.STRATEGY_NAME;

        ReservationAllocator allocator = allocatorSelector.getAllocator(strategyName);
        int claimedCount = allocator.claim(reservationId);

        if (claimedCount < 0) {
            log.warn("Cannot claim reservation: allocator failed for ID: {}", reservationId);
            recordCounter("inventory.reservation.claims", "status", "FAILED");
            return false;
        }

        if (claimedCount == 0) {
            log.info("All units for reservationId {} already claimed. Idempotent success.", reservationId);
            recordCounter("inventory.reservation.claims", "status", "ALREADY_CLAIMED");
            return true;
        }

        String sku = headerOpt.map(InventoryReservation::getSku).orElseGet(() -> {
            List<InventoryReservationUnit> units = unitRepository.findByReservationId(reservationId);
            return !units.isEmpty() ? units.get(0).getSku() : null;
        });

        if (sku == null) {
            recordCounter("inventory.reservation.claims", "status", "FAILED");
            return false;
        }

        // Shorten master-row lock duration: stage outbox event & stock transaction first
        transactionRepository.save(new StockTransaction(sku, -claimedCount, "RESERVATION_CLAIM", reservationId));

        if (UnitPoolSkipLockedAllocator.STRATEGY_NAME.equals(strategyName)) {
            // Atomic deduction from master ledger (last write before commit)
            int updatedRows = inventoryRepository.decrementStockIfSufficient(sku, claimedCount);
            if (updatedRows == 0) {
                log.error("Failed to decrement master stock for SKU: {} by count: {}. Insufficient stock on hand!", sku, claimedCount);
                recordCounter("inventory.reservation.claims", "status", "FAILED");
                throw new IllegalStateException("Insufficient master stock to claim reserved units for SKU: " + sku);
            }
        }

        publishStockUpdateEvent(sku, 0, "RESERVATION_CLAIMED");

        if (headerOpt.isPresent()) {
            InventoryReservation header = headerOpt.get();
            header.markCompleted("GATEWAY-CALLBACK");
            reservationRepository.save(header);
        }

        log.info("Successfully claimed {} reserved units for SKU: {} (reservationId: {})", claimedCount, sku, reservationId);
        recordCounter("inventory.reservation.claims", "status", "SUCCESS", "sku", sku);
        return true;
    }

    private void publishStockUpdateEvent(String sku, int newQty, String eventType) {
        if (WarmupContext.isWarmupActive()) {
            log.trace("Warm-up active: suppressing outbox and Kafka event publication for SKU: {}", sku);
            return;
        }
        if (outboxEventRepository != null) {
            try {
                StockUpdateEvent event = new StockUpdateEvent(sku, newQty, eventType);
                String payload = objectMapper.writeValueAsString(event);
                outboxEventRepository.save(new OutboxEvent("INVENTORY", sku, eventType, payload));
            } catch (Exception e) {
                log.warn("Failed to stage Transactional Outbox record for SKU {}: {}", sku, e.getMessage());
            }
        } else if (eventPublisher != null) {
            eventPublisher.sendStockUpdateEvent(new StockUpdateEvent(sku, newQty, eventType));
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean releaseReservation(String reservationId) {
        return releaseReservation(reservationId, null, true);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean releaseReservation(String reservationId, String currentUser, boolean isAdminOrManager) {
        Optional<InventoryReservation> headerOpt = reservationRepository.findById(reservationId);
        if (headerOpt.isPresent()) {
            InventoryReservation header = headerOpt.get();
            if (header.getReservedByUser() != null && !header.getReservedByUser().isBlank() && !isAdminOrManager) {
                if (!header.getReservedByUser().equalsIgnoreCase(currentUser)) {
                    log.warn("Unauthorized attempt by user '{}' to release reservation '{}' owned by '{}'",
                            currentUser, reservationId, header.getReservedByUser());
                    throw new SecurityException("User not authorized to release reservation: " + reservationId);
                }
            }
            if (InventoryReservation.STATUS_FAILED.equals(header.getStatus())) {
                log.info("Reservation {} already released/failed. Idempotent success returned.", reservationId);
                return true;
            }
        }

        String strategyName = headerOpt.isPresent() && headerOpt.get().getAllocationStrategy() != null
                ? headerOpt.get().getAllocationStrategy()
                : UnitPoolSkipLockedAllocator.STRATEGY_NAME;

        ReservationAllocator allocator = allocatorSelector.getAllocator(strategyName);
        boolean released = allocator.release(reservationId);

        if (released || (headerOpt.isPresent() && InventoryReservation.STATUS_PENDING_PAYMENT.equals(headerOpt.get().getStatus()))) {
            if (headerOpt.isPresent()) {
                InventoryReservation header = headerOpt.get();
                header.markFailed();
                reservationRepository.save(header);
            }
            log.info("Released reservationId: {}", reservationId);
            return true;
        }
        return false;
    }

    @Scheduled(fixedRate = 15000)
    @SchedulerLock(name = "InventoryReservationService_cleanupExpiredReservations", lockAtLeastFor = "5s", lockAtMostFor = "2m")
    public void cleanupExpiredReservations() {
        long startTime = System.currentTimeMillis();
        long timeBudgetMs = 5000;
        Instant now = Instant.now();

        if (allocatorSelector != null) {
            for (ReservationAllocator allocator : allocatorSelector.allAllocators()) {
                allocator.expire(now);
            }
        } else {
            unitPoolSkipLockedAllocator.expire(now);
        }

        while (System.currentTimeMillis() - startTime < timeBudgetMs) {
            List<InventoryReservation> batch = reservationRepository.findTop500ByStatusAndExpiresAtBefore(
                    InventoryReservation.STATUS_PENDING_PAYMENT,
                    now
            );
            if (batch.isEmpty()) {
                break;
            }

            if (transactionTemplate != null) {
                transactionTemplate.executeWithoutResult(status -> processExpiredHeaderBatch(batch));
            } else {
                processExpiredHeaderBatch(batch);
            }
        }
    }

    private void processExpiredHeaderBatch(List<InventoryReservation> batch) {
        for (InventoryReservation res : batch) {
            if (com.smartinventory.inventory.service.reservation.CounterReservationAllocator.STRATEGY_NAME.equals(res.getAllocationStrategy())) {
                ReservationAllocator counterAlloc = allocatorSelector != null
                        ? allocatorSelector.getAllocator(com.smartinventory.inventory.service.reservation.CounterReservationAllocator.STRATEGY_NAME)
                        : null;
                if (counterAlloc instanceof com.smartinventory.inventory.service.reservation.CounterReservationAllocator cra) {
                    cra.releaseWithStatus(res.getReservationId(), InventoryReservation.STATUS_EXPIRED);
                } else if (counterAlloc != null) {
                    counterAlloc.release(res.getReservationId());
                    res.markExpired();
                } else {
                    res.markExpired();
                }
            } else {
                res.markExpired();
            }
        }
        reservationRepository.saveAll(batch);
        log.info("Auto-reaper marked batch of {} reservation headers as EXPIRED", batch.size());
    }

    @Scheduled(fixedRate = 60000)
    @SchedulerLock(name = "InventoryReservationService_cleanupClaimedReservations", lockAtLeastFor = "10s", lockAtMostFor = "5m")
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void cleanupClaimedReservations() {
        Instant threshold = Instant.now().minus(java.time.Duration.ofHours(1));
        List<InventoryReservationUnit> claimedOld = unitRepository.findByStatusAndCreatedAtBefore(
                InventoryReservationUnit.STATUS_CLAIMED,
                threshold
        );
        if (!claimedOld.isEmpty()) {
            unitRepository.deleteAllInBatch(claimedOld);
            log.info("Auto-reaper purged {} old claimed reservation units to maintain bounded table size", claimedOld.size());
        }
    }

    @Scheduled(fixedRate = 30000)
    @SchedulerLock(name = "InventoryReservationService_topUpPools", lockAtLeastFor = "5s", lockAtMostFor = "2m")
    public void topUpPools() {
        if (!topupEnabled) {
            return;
        }

        List<String> targetSkus = new ArrayList<>();
        if (reservationProperties != null && reservationProperties.getHotSkus() != null) {
            targetSkus.addAll(reservationProperties.getHotSkus());
        }

        List<InventoryReservation> active = reservationRepository.findByStatus(InventoryReservation.STATUS_PENDING_PAYMENT);
        for (InventoryReservation res : active) {
            if (!targetSkus.contains(res.getSku())) {
                targetSkus.add(res.getSku());
            }
        }

        int poolSize = reservationProperties != null ? reservationProperties.getPoolSize() : 500;
        int hotPoolSize = reservationProperties != null ? reservationProperties.getHotPoolSize() : 1000;

        for (String sku : targetSkus) {
            try {
                if (transactionTemplate != null) {
                    transactionTemplate.executeWithoutResult(status -> {
                        long available = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE);
                        int target = (reservationProperties != null && reservationProperties.getHotSkus() != null && reservationProperties.getHotSkus().contains(sku)) ? hotPoolSize : poolSize;
                        if (available < (target * 0.4)) {
                            replenishPoolFromMasterLedger(sku, target);
                        }
                    });
                } else {
                    long available = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE);
                    int target = (reservationProperties != null && reservationProperties.getHotSkus() != null && reservationProperties.getHotSkus().contains(sku)) ? hotPoolSize : poolSize;
                    if (available < (target * 0.4)) {
                        replenishPoolFromMasterLedger(sku, target);
                    }
                }
            } catch (Exception e) {
                log.debug("Top-up skipped for SKU {}: {}", sku, e.getMessage());
            }
        }
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public void replenishPoolFromMasterLedger(String sku, int minimumNeeded) {
        unitPoolSkipLockedAllocator.replenishPoolFromMasterLedger(sku, minimumNeeded);
    }

    @Transactional(readOnly = true)
    public PoolStatusDto getPoolStatus(String sku) {
        long available = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_AVAILABLE);
        long reserved = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_RESERVED);
        long claimed = unitRepository.countBySkuAndStatus(sku, InventoryReservationUnit.STATUS_CLAIMED);
        long total = unitRepository.countBySku(sku);

        InventoryItem item = inventoryRepository.findBySku(sku).orElse(null);
        int masterStock = item != null ? item.getQuantity() : 0;

        return new PoolStatusDto(sku, masterStock, available, reserved, claimed, total);
    }

    @Transactional(readOnly = true)
    public List<InventoryReservation> getActiveReservations() {
        return reservationRepository.findByStatus(InventoryReservation.STATUS_PENDING_PAYMENT);
    }

    public record ReservationResult(
            String reservationId,
            String sku,
            int quantityReserved,
            String status,
            Instant expiresAt,
            String message
    ) {}

    public record PoolStatusDto(
            String sku,
            int masterStock,
            long availableUnits,
            long reservedUnits,
            long claimedUnits,
            long totalUnitsInPool
    ) {}
}
