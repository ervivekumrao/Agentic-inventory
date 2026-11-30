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
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
public class InventoryService {

    private static final Logger log = LoggerFactory.getLogger(InventoryService.class);

    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository transactionRepository;
    private final EventPublisher eventPublisher;
    private final InventoryReservationUnitRepository unitRepository;
    private final OutboxEventRepository outboxEventRepository;

    @Autowired
    public InventoryService(InventoryRepository inventoryRepository,
                            StockTransactionRepository transactionRepository,
                            @Autowired(required = false) EventPublisher eventPublisher,
                            @Autowired(required = false) InventoryReservationUnitRepository unitRepository,
                            @Autowired(required = false) OutboxEventRepository outboxEventRepository) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.eventPublisher = eventPublisher;
        this.unitRepository = unitRepository;
        this.outboxEventRepository = outboxEventRepository;
    }

    public List<InventoryItem> getAllInventory() {
        log.trace("Fetching all inventory items from repository");
        return inventoryRepository.findAll();
    }

    private static final com.fasterxml.jackson.databind.ObjectMapper OBJECT_MAPPER = new com.fasterxml.jackson.databind.ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    public org.springframework.data.domain.Page<InventoryItem> getAllInventoryPaged(boolean lowStockOnly, org.springframework.data.domain.Pageable pageable) {
        log.trace("Fetching paged inventory items (lowStockOnly={})", lowStockOnly);
        org.springframework.data.domain.Pageable sortedPageable = pageable;
        if (pageable.getSort().isUnsorted()) {
            sortedPageable = org.springframework.data.domain.PageRequest.of(
                    pageable.getPageNumber(),
                    pageable.getPageSize(),
                    org.springframework.data.domain.Sort.by("sku")
            );
        }
        if (lowStockOnly) {
            return inventoryRepository.findLowStockItems(sortedPageable);
        }
        return inventoryRepository.findAll(sortedPageable);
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

    @Transactional
    public InventoryItem createInventoryItem(InventoryItem item) {
        log.debug("Creating inventory item for SKU: {}", item.getSku());
        if (inventoryRepository.existsBySku(item.getSku())) {
            log.warn("Attempted to create duplicate inventory item for SKU: {}", item.getSku());
            throw new IllegalArgumentException("Inventory item for SKU " + item.getSku() + " already exists.");
        }
        InventoryItem saved = inventoryRepository.save(item);
        transactionRepository.save(new StockTransaction(saved.getSku(), saved.getQuantity(), "INITIAL", "SETUP"));
        saveOutboxEvent(saved.getSku(), saved.getQuantity(), "CREATED");
        log.debug("Inventory item saved and outbox event persisted for SKU: {}", saved.getSku());
        return saved;
    }

    @Transactional
    public List<InventoryItem> createInventoryItemsBulk(List<InventoryItem> items) {
        log.debug("Bulk creating {} inventory items", items.size());
        List<InventoryItem> savedItems = inventoryRepository.saveAll(items);
        for (InventoryItem saved : savedItems) {
            transactionRepository.save(new StockTransaction(saved.getSku(), saved.getQuantity(), "INITIAL", "SETUP"));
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
        log.debug("Adjusting stock for SKU: {} by {}", sku, quantityChange);
        InventoryItem item = inventoryRepository.findBySku(sku)
                .orElseThrow(() -> {
                    log.warn("Stock adjustment failed, SKU not found: {}", sku);
                    return new IllegalArgumentException("Inventory item not found for SKU: " + sku);
                });

        int newQuantity = item.getQuantity() + quantityChange;
        if (newQuantity < 0) {
            log.warn("Insufficient stock for SKU: {}. Current: {}, Requested change: {}", sku, item.getQuantity(), quantityChange);
            throw new IllegalArgumentException("Insufficient stock for SKU: " + sku + ". Current: " + item.getQuantity() + ", Requested change: " + quantityChange);
        }

        item.setQuantity(newQuantity);
        InventoryItem updated = inventoryRepository.save(item);

        transactionRepository.save(new StockTransaction(sku, quantityChange, transactionType, referenceId));
        saveOutboxEvent(sku, newQuantity, transactionType);

        log.debug("Updated stock for SKU: {} to new quantity: {}", sku, newQuantity);
        return updated;
    }

    @Transactional
    public void deleteInventoryItem(String sku) {
        log.info("Deleting inventory item for SKU: {}", sku);
        if (!inventoryRepository.existsBySku(sku)) {
            log.warn("Delete failed, SKU not found: {}", sku);
            throw new IllegalArgumentException("Inventory item not found for SKU: " + sku);
        }

        inventoryRepository.deleteBySku(sku);
        if (unitRepository != null) {
            unitRepository.deleteBySku(sku);
        }
        transactionRepository.save(new StockTransaction(sku, 0, "DELETED", "MANUAL"));
        saveOutboxEvent(sku, 0, "DELETED");
        log.info("Successfully deleted inventory item and associated units for SKU: {}", sku);
    }

    public List<StockTransaction> getTransactionsForSku(String sku) {
        log.trace("Fetching transaction history for SKU: {}", sku);
        return transactionRepository.findBySku(sku);
    }
}
