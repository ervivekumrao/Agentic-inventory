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

import com.smartinventory.inventory.kafka.EventPublisher;
import com.smartinventory.inventory.kafka.StockUpdateEvent;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.model.PurchaseOrder;
import com.smartinventory.inventory.model.StockPosition;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.model.StockTransactionType;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import com.smartinventory.inventory.repository.StockPositionRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import jakarta.persistence.criteria.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private static final List<String> OPEN_PO_STATUSES = List.of(
            PurchaseOrder.STATUS_DRAFT,
            PurchaseOrder.STATUS_PENDING_APPROVAL,
            PurchaseOrder.STATUS_APPROVED
    );

    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository transactionRepository;
    private final EventPublisher eventPublisher;
    private final InventoryReservationUnitRepository unitRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final com.smartinventory.inventory.service.reservation.PoolTrimmer poolTrimmer;
    private final StockPositionRepository stockPositionRepository;
    private final InventoryReservationRepository reservationRepository;
    private final PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    public InventoryService(InventoryRepository inventoryRepository,
                            StockTransactionRepository transactionRepository,
                            @Autowired(required = false) EventPublisher eventPublisher,
                            @Autowired(required = false) InventoryReservationUnitRepository unitRepository,
                            @Autowired(required = false) OutboxEventRepository outboxEventRepository,
                            @Autowired(required = false) com.smartinventory.inventory.service.reservation.PoolTrimmer poolTrimmer,
                            @Autowired(required = false) StockPositionRepository stockPositionRepository,
                            @Autowired(required = false) InventoryReservationRepository reservationRepository,
                            @Autowired(required = false) PurchaseOrderRepository purchaseOrderRepository) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.eventPublisher = eventPublisher;
        this.unitRepository = unitRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.poolTrimmer = poolTrimmer != null ? poolTrimmer : (unitRepository != null ? new com.smartinventory.inventory.service.reservation.PoolTrimmer(unitRepository) : null);
        this.stockPositionRepository = stockPositionRepository;
        this.reservationRepository = reservationRepository;
        this.purchaseOrderRepository = purchaseOrderRepository;
    }

    public InventoryService(InventoryRepository inventoryRepository,
                            StockTransactionRepository transactionRepository,
                            EventPublisher eventPublisher,
                            InventoryReservationUnitRepository unitRepository,
                            OutboxEventRepository outboxEventRepository,
                            com.smartinventory.inventory.service.reservation.PoolTrimmer poolTrimmer,
                            StockPositionRepository stockPositionRepository) {
        this(inventoryRepository, transactionRepository, eventPublisher, unitRepository, outboxEventRepository,
                poolTrimmer, stockPositionRepository, null, null);
    }

    public InventoryService(InventoryRepository inventoryRepository,
                            StockTransactionRepository transactionRepository,
                            EventPublisher eventPublisher,
                            InventoryReservationUnitRepository unitRepository,
                            OutboxEventRepository outboxEventRepository,
                            com.smartinventory.inventory.service.reservation.PoolTrimmer poolTrimmer) {
        this(inventoryRepository, transactionRepository, eventPublisher, unitRepository, outboxEventRepository,
                poolTrimmer, null, null, null);
    }

    public List<InventoryItem> getAllInventory() {
        log.trace("Fetching all inventory items from repository");
        return inventoryRepository.findAll();
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper OBJECT_MAPPER = new com.fasterxml.jackson.databind.ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    public Page<InventoryItem> getAllInventoryPaged(boolean lowStockOnly, Pageable pageable) {
        return searchInventoryPaged(null, null, lowStockOnly, pageable);
    }

    public Page<InventoryItem> searchInventoryPaged(String query, String location, Boolean lowStockOnly, Pageable pageable) {
        log.trace("Searching paged inventory items (q={}, location={}, lowStock={})", query, location, lowStockOnly);
        Pageable sortedPageable = pageable;
        if (pageable.getSort().isUnsorted()) {
            sortedPageable = PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    Sort.by("sku")
            );
        }

        Specification<InventoryItem> spec = (root, q, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (query != null && !query.isBlank()) {
                predicates.add(cb.like(cb.lower(root.get("sku")), "%" + query.trim().toLowerCase() + "%"));
            }
            if (location != null && !location.isBlank()) {
                predicates.add(cb.equal(cb.lower(root.get("warehouseLocation")), location.trim().toLowerCase()));
            }
            if (Boolean.TRUE.equals(lowStockOnly)) {
                predicates.add(cb.lessThanOrEqualTo(root.get("quantity"), root.get("reorderThreshold")));
            }
            return cb.and(predicates.toArray(new Predicate[0]));
        };

        return inventoryRepository.findAll(spec, sortedPageable);
    }

    public Optional<InventoryItem> getInventoryBySku(String sku) {
        log.trace("Fetching inventory item by SKU: {}", sku);
        return inventoryRepository.findBySku(sku);
    }

    public List<InventoryItem> getLowStockItems() {
        log.trace("Evaluating low stock items against reorder thresholds via database index");
        List<InventoryItem> lowStockItems = inventoryRepository.findLowStockItems();
        log.debug("Identified {} low stock items from database query", lowStockItems.size());
        return lowStockItems;
    }

    private OutboxEvent saveOutboxEvent(String sku, int quantity, String eventType) {
        if (outboxEventRepository == null) {
            return null;
        }
        try {
            StockUpdateEvent event = new StockUpdateEvent(sku, quantity, eventType);
            String payload = OBJECT_MAPPER.writeValueAsString(event);
            return outboxEventRepository.save(new OutboxEvent("INVENTORY", sku, eventType, payload));
        } catch (Exception e) {
            log.warn("Failed to persist Transactional Outbox record for SKU {}: {}", sku, e.getMessage());
            return null;
        }
    }

    private void syncDefaultStockPosition(InventoryItem item, int quantityDelta) {
        if (stockPositionRepository == null || item == null) {
            return;
        }
        String location = (item.getWarehouseLocation() != null && !item.getWarehouseLocation().isBlank())
                ? item.getWarehouseLocation()
                : "Central-Hub";
        Optional<StockPosition> existingPos = stockPositionRepository.findBySkuAndLocationIdAndLotId(item.getSku(), location, "DEFAULT");
        if (existingPos.isPresent()) {
            StockPosition pos = existingPos.get();
            pos.setOnHandQuantity(Math.max(0, pos.getOnHandQuantity() + quantityDelta));
            stockPositionRepository.save(pos);
        } else {
            stockPositionRepository.save(new StockPosition(item.getSku(), location, Math.max(0, item.getQuantity())));
        }
    }

    @Transactional
    public InventoryItem createInventoryItem(InventoryItem item) {
        log.debug("Creating inventory item for SKU: {}", item.getSku());
        if (inventoryRepository.existsBySku(item.getSku())) {
            log.warn("Attempted to create duplicate inventory item for SKU: {}", item.getSku());
            throw new IllegalArgumentException("Inventory item for SKU " + item.getSku() + " already exists.");
        }

        Optional<InventoryItem> softDeletedOpt = inventoryRepository.findBySkuIncludingDeleted(item.getSku());
        InventoryItem toSave;
        if (softDeletedOpt.isPresent()) {
            toSave = softDeletedOpt.get();
            toSave.setDeletedAt(null);
            toSave.setQuantity(item.getQuantity());
            toSave.setReservedQuantity(0);
            toSave.setReorderThreshold(item.getReorderThreshold());
            toSave.setWarehouseLocation(item.getWarehouseLocation());
            log.info("Restoring soft-deleted inventory item for SKU: {}", item.getSku());
        } else {
            toSave = item;
        }

        InventoryItem saved = inventoryRepository.save(toSave);
        syncDefaultStockPosition(saved, saved.getQuantity() != null ? saved.getQuantity() : 0);
        transactionRepository.save(new StockTransaction(
                saved.getSku(),
                saved.getQuantity(),
                StockTransactionType.INITIAL.name(),
                "SETUP",
                com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM"),
                "API"
        ));
        saveOutboxEvent(saved.getSku(), saved.getQuantity(), "CREATED");
        log.debug("Inventory item saved and outbox event persisted for SKU: {}", saved.getSku());
        return saved;
    }

    @Transactional
    public InventoryItem updateInventoryItem(String sku, Integer reorderThreshold, String warehouseLocation) {
        log.debug("Updating inventory item for SKU: {}", sku);
        InventoryItem item = inventoryRepository.findBySku(sku)
                .orElseThrow(() -> {
                    log.warn("Update failed, SKU not found: {}", sku);
                    return new IllegalArgumentException("Inventory item not found for SKU: " + sku);
                });

        if (reorderThreshold != null) {
            item.setReorderThreshold(reorderThreshold);
        }
        if (warehouseLocation != null && !warehouseLocation.isBlank()) {
            item.setWarehouseLocation(warehouseLocation);
        }

        InventoryItem updated = inventoryRepository.save(item);
        saveOutboxEvent(sku, updated.getQuantity(), "UPDATED");
        log.debug("Updated inventory item for SKU: {}", sku);
        return updated;
    }

    @Transactional
    public List<InventoryItem> createInventoryItemsBulk(List<InventoryItem> items) {
        log.debug("Bulk creating {} inventory items", items.size());
        String actor = com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM");
        List<InventoryItem> prepared = new ArrayList<>(items.size());
        for (InventoryItem candidate : items) {
            Optional<InventoryItem> softDeletedOpt = inventoryRepository.findBySkuIncludingDeleted(candidate.getSku());
            if (softDeletedOpt.isPresent() && softDeletedOpt.get().getDeletedAt() != null) {
                InventoryItem restored = softDeletedOpt.get();
                restored.setDeletedAt(null);
                restored.setQuantity(candidate.getQuantity());
                restored.setReservedQuantity(0);
                restored.setReorderThreshold(candidate.getReorderThreshold());
                restored.setWarehouseLocation(candidate.getWarehouseLocation());
                prepared.add(restored);
            } else {
                prepared.add(candidate);
            }
        }
        List<InventoryItem> savedItems = inventoryRepository.saveAll(prepared);
        for (InventoryItem saved : savedItems) {
            syncDefaultStockPosition(saved, saved.getQuantity() != null ? saved.getQuantity() : 0);
            transactionRepository.save(new StockTransaction(
                    saved.getSku(),
                    saved.getQuantity(),
                    StockTransactionType.INITIAL.name(),
                    "SETUP",
                    actor,
                    "BULK_API"
            ));
            try {
                saveOutboxEvent(saved.getSku(), saved.getQuantity(), "CREATED");
            } catch (Exception e) {
                log.warn("Failed to persist outbox event for bulk item {}: {}", saved.getSku(), e.getMessage());
            }
        }
        log.debug("Successfully bulk-saved {} inventory items", savedItems.size());
        return savedItems;
    }

    @Transactional
    public InventoryItem adjustStock(String sku, int quantityChange, String transactionType, String referenceId) {
        String canonicalType = StockTransactionType.fromStringOrThrow(transactionType).name();
        log.debug("Adjusting stock for SKU: {} by {} (type={})", sku, quantityChange, canonicalType);
        InventoryItem item = inventoryRepository.findBySkuForUpdate(sku)
                .orElseThrow(() -> {
                    log.warn("Stock adjustment failed, SKU not found: {}", sku);
                    return new IllegalArgumentException("Inventory item not found for SKU: " + sku);
                });

        String defaultSource = StockTransactionType.PO_RECEIVING.name().equals(canonicalType) ? "PO_RECEIVING" : "API";
        String source = com.smartinventory.inventory.security.ActorContext.currentSourceOr(defaultSource);
        return applyQuantityAdjustment(item, quantityChange, canonicalType, referenceId, source);
    }

    @Transactional
    public void applyImportItem(InventoryItem imported, String referenceId) {
        String sku = imported.getSku();
        int targetQty = imported.getQuantity() != null ? imported.getQuantity() : 0;
        if (targetQty < 0) {
            throw new IllegalArgumentException("Quantity cannot be negative for SKU " + sku + ": " + targetQty);
        }
        int targetThreshold = imported.getReorderThreshold() != null ? imported.getReorderThreshold() : 10;
        String targetLocation = (imported.getWarehouseLocation() != null && !imported.getWarehouseLocation().isBlank())
                ? imported.getWarehouseLocation().trim()
                : "Central-Hub";

        Optional<InventoryItem> existingOpt = inventoryRepository.findBySkuForUpdate(sku);
        if (existingOpt.isEmpty()) {
            Optional<InventoryItem> softDeletedOpt = inventoryRepository.findBySkuIncludingDeleted(sku);
            InventoryItem newItem;
            if (softDeletedOpt.isPresent()) {
                newItem = softDeletedOpt.get();
                newItem.setDeletedAt(null);
                newItem.setQuantity(targetQty);
                newItem.setReservedQuantity(0);
                newItem.setReorderThreshold(targetThreshold);
                newItem.setWarehouseLocation(targetLocation);
            } else {
                newItem = new InventoryItem(sku, targetQty, targetThreshold, targetLocation);
            }
            InventoryItem saved = inventoryRepository.save(newItem);
            syncDefaultStockPosition(saved, targetQty);
            if (targetQty != 0) {
                transactionRepository.save(new StockTransaction(
                        sku,
                        targetQty,
                        StockTransactionType.IMPORT_ADJUSTMENT.name(),
                        referenceId,
                        com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM"),
                        "CSV_IMPORT"
                ));
            }
            saveOutboxEvent(sku, targetQty, "IMPORTED");
            return;
        }

        InventoryItem existing = existingOpt.get();
        int oldQty = existing.getQuantity() != null ? existing.getQuantity() : 0;
        int delta = targetQty - oldQty;
        boolean metadataChanged = !Objects.equals(existing.getReorderThreshold(), targetThreshold)
                || !targetLocation.equals(existing.getWarehouseLocation());

        if (delta == 0 && !metadataChanged) {
            // Unchanged SKU: zero ledger rows and zero unnecessary writes.
            return;
        }

        existing.setReorderThreshold(targetThreshold);
        existing.setWarehouseLocation(targetLocation);

        if (delta != 0) {
            applyQuantityAdjustment(existing, delta, StockTransactionType.IMPORT_ADJUSTMENT.name(), referenceId, "CSV_IMPORT");
        } else {
            InventoryItem updated = inventoryRepository.save(existing);
            syncDefaultStockPosition(updated, 0);
            saveOutboxEvent(sku, updated.getQuantity(), "UPDATED");
        }
    }

    private InventoryItem applyQuantityAdjustment(InventoryItem item, int quantityChange, String canonicalType, String referenceId, String source) {
        String sku = item.getSku();
        long unitPoolReserved = unitRepository != null
                ? unitRepository.countBySkuAndStatus(sku, com.smartinventory.inventory.model.InventoryReservationUnit.STATUS_RESERVED)
                : 0L;
        int currentQty = item.getQuantity() != null ? item.getQuantity() : 0;
        int newQuantity = currentQty + quantityChange;
        if (newQuantity < 0) {
            log.warn("Insufficient stock for SKU: {}. Current: {}, Requested change: {}", sku, currentQty, quantityChange);
            throw new IllegalArgumentException("Insufficient stock for SKU: " + sku + ". Current: " + currentQty + ", Requested change: " + quantityChange);
        }

        if (newQuantity < unitPoolReserved) {
            log.warn("Cannot reduce stock for SKU {}. Current: {}, Change: {}, Active reserved units: {}",
                    sku, currentQty, quantityChange, unitPoolReserved);
            throw new IllegalArgumentException("Cannot reduce stock for SKU " + sku + " below active reserved units (" + unitPoolReserved + ")");
        }

        item.setQuantity(newQuantity);
        InventoryItem updated = inventoryRepository.save(item);

        if (quantityChange < 0 && poolTrimmer != null) {
            long maxAvailableAllowed = Math.max(0L, newQuantity - unitPoolReserved);
            poolTrimmer.trimTo(sku, maxAvailableAllowed);
        }

        syncDefaultStockPosition(updated, quantityChange);
        transactionRepository.save(new StockTransaction(
                sku,
                quantityChange,
                canonicalType,
                referenceId,
                com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM"),
                source
        ));
        saveOutboxEvent(sku, newQuantity, canonicalType);

        log.debug("Updated stock for SKU: {} to new quantity: {} (delta={}, type={})", sku, newQuantity, quantityChange, canonicalType);
        return updated;
    }

    @Transactional
    public void deleteInventoryItem(String sku) {
        log.info("Soft-deleting inventory item for SKU: {}", sku);
        InventoryItem item = inventoryRepository.findBySkuForUpdate(sku)
                .orElseThrow(() -> {
                    log.warn("Delete failed, SKU not found: {}", sku);
                    return new IllegalArgumentException("Inventory item not found for SKU: " + sku);
                });

        long pendingReservations = reservationRepository != null
                ? reservationRepository.countBySkuAndStatus(sku, InventoryReservation.STATUS_PENDING_PAYMENT)
                : 0L;
        long reservedUnits = unitRepository != null
                ? unitRepository.countBySkuAndStatus(sku, com.smartinventory.inventory.model.InventoryReservationUnit.STATUS_RESERVED)
                : 0L;
        int counterReserved = item.getReservedQuantity() != null ? item.getReservedQuantity() : 0;
        if (pendingReservations > 0 || reservedUnits > 0 || counterReserved > 0) {
            throw new IllegalStateException("Cannot delete inventory item for SKU " + sku
                    + ": active reservations exist.");
        }

        long openPoLines = purchaseOrderRepository != null
                ? purchaseOrderRepository.countOpenPoLinesForSku(sku, OPEN_PO_STATUSES)
                : 0L;
        if (openPoLines > 0) {
            throw new IllegalStateException("Cannot delete inventory item for SKU " + sku
                    + ": open purchase order lines exist.");
        }

        int previousQuantity = item.getQuantity() != null ? item.getQuantity() : 0;
        item.setDeletedAt(Instant.now());
        item.setQuantity(0);
        item.setReservedQuantity(0);
        inventoryRepository.save(item);

        if (stockPositionRepository != null) {
            List<StockPosition> positions = stockPositionRepository.findBySku(sku);
            for (StockPosition pos : positions) {
                pos.setOnHandQuantity(0);
                pos.setReservedQuantity(0);
                stockPositionRepository.save(pos);
            }
        }

        if (unitRepository != null) {
            unitRepository.deleteBySku(sku);
        }

        transactionRepository.save(new StockTransaction(
                sku,
                -previousQuantity,
                StockTransactionType.DELETED.name(),
                "MANUAL",
                com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM"),
                "API"
        ));
        saveOutboxEvent(sku, 0, "DELETED");
        log.info("Successfully soft-deleted inventory item and released pool units for SKU: {}", sku);
    }

    @Transactional
    public com.smartinventory.inventory.dto.StockTransferResponse transferStock(com.smartinventory.inventory.dto.StockTransferRequest req) {
        if (req == null) {
            throw new IllegalArgumentException("Transfer request must not be null");
        }
        String sku = req.sku().trim();
        String fromLocation = req.fromLocationId().trim();
        String toLocation = req.toLocationId().trim();
        String lotId = (req.lotId() != null && !req.lotId().isBlank()) ? req.lotId().trim() : "DEFAULT";
        int quantity = req.quantity() != null ? req.quantity() : 0;

        if (quantity <= 0) {
            throw new IllegalArgumentException("Transfer quantity must be positive");
        }
        if (fromLocation.equalsIgnoreCase(toLocation)) {
            throw new IllegalArgumentException("Source and destination locations must be different");
        }
        if (stockPositionRepository == null) {
            throw new IllegalStateException("Multi-location stock position repository is unavailable");
        }

        String referenceId = (req.referenceId() != null && !req.referenceId().isBlank())
                ? req.referenceId().trim()
                : "XFER-" + java.util.UUID.randomUUID().toString().substring(0, 8).toUpperCase();

        InventoryItem item = inventoryRepository.findBySkuForUpdate(sku)
                .orElseThrow(() -> new IllegalArgumentException("Inventory item not found for SKU: " + sku));

        // Acquire row locks on source and destination positions in deterministic location order to prevent deadlocks
        String firstLoc = fromLocation.compareTo(toLocation) <= 0 ? fromLocation : toLocation;
        String secondLoc = fromLocation.compareTo(toLocation) <= 0 ? toLocation : fromLocation;

        Optional<StockPosition> firstOpt = stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate(sku, firstLoc, lotId);
        Optional<StockPosition> secondOpt = stockPositionRepository.findBySkuAndLocationIdAndLotIdForUpdate(sku, secondLoc, lotId);

        Optional<StockPosition> fromOpt = fromLocation.equals(firstLoc) ? firstOpt : secondOpt;
        Optional<StockPosition> toOpt = toLocation.equals(firstLoc) ? firstOpt : secondOpt;

        StockPosition fromPos;
        if (fromOpt.isPresent()) {
            fromPos = fromOpt.get();
        } else {
            List<StockPosition> existingPositions = stockPositionRepository.findBySku(sku);
            if ((existingPositions == null || existingPositions.isEmpty())
                    && "DEFAULT".equals(lotId)
                    && fromLocation.equalsIgnoreCase(item.getWarehouseLocation())) {
                fromPos = new StockPosition(sku, fromLocation, Math.max(0, item.getQuantity() != null ? item.getQuantity() : 0));
            } else {
                throw new IllegalArgumentException("Insufficient available stock at location " + fromLocation + " for SKU " + sku);
            }
        }

        int availableAtSource = fromPos.getAvailableToPromise();
        if (availableAtSource < quantity) {
            throw new IllegalArgumentException("Insufficient available stock at location " + fromLocation
                    + " for SKU " + sku + ". Available: " + availableAtSource + ", Requested: " + quantity);
        }

        StockPosition toPos = toOpt.orElseGet(() -> new StockPosition(sku, toLocation, lotId, 0, 0, 0));

        fromPos.setOnHandQuantity(fromPos.getOnHandQuantity() - quantity);
        toPos.setOnHandQuantity(toPos.getOnHandQuantity() + quantity);

        StockPosition savedFrom = stockPositionRepository.save(fromPos);
        StockPosition savedTo = stockPositionRepository.save(toPos);

        String actor = com.smartinventory.inventory.security.ActorContext.currentActorOr("SYSTEM");
        transactionRepository.save(new StockTransaction(
                sku,
                -quantity,
                StockTransactionType.TRANSFER_OUT.name(),
                referenceId,
                actor,
                "TRANSFER"
        ));
        transactionRepository.save(new StockTransaction(
                sku,
                quantity,
                StockTransactionType.TRANSFER_IN.name(),
                referenceId,
                actor,
                "TRANSFER"
        ));

        int totalQuantity = item.getQuantity() != null ? item.getQuantity() : 0;
        saveOutboxEvent(sku, totalQuantity, "TRANSFERRED");

        log.info("Transferred {} units of SKU {} from {} to {} (ref={})",
                quantity, sku, fromLocation, toLocation, referenceId);

        return new com.smartinventory.inventory.dto.StockTransferResponse(
                sku,
                fromLocation,
                toLocation,
                lotId,
                quantity,
                savedFrom.getOnHandQuantity(),
                savedTo.getOnHandQuantity(),
                totalQuantity,
                referenceId
        );
    }

    public List<StockTransaction> getTransactionsForSku(String sku) {
        log.trace("Fetching transaction history for SKU: {}", sku);
        return transactionRepository.findBySku(sku);
    }
}
