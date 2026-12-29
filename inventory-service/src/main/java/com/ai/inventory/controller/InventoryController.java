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

package com.ai.inventory.controller;

import com.ai.inventory.db.dialect.QueryDialect;
import com.ai.inventory.dto.BulkImportResult;
import com.ai.inventory.dto.CreateInventoryItemRequest;
import com.ai.inventory.dto.PagedResponse;
import com.ai.inventory.dto.StockAdjustmentRequest;
import com.ai.inventory.dto.UpdateInventoryItemRequest;
import com.ai.inventory.importer.BulkDataImporter;
import com.ai.inventory.model.InventoryItem;
import com.ai.inventory.model.StockTransaction;
import com.ai.inventory.repository.InventoryRepository;
import com.ai.inventory.repository.InventorySummaryProjection;
import com.ai.inventory.repository.WarehouseSummaryProjection;
import com.ai.inventory.security.sqli.SqlInjectionDetector;
import com.ai.inventory.service.CatalogCacheService;
import com.ai.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping(value = {"/api/v1/inventory", "/api/inventory"}, produces = MediaType.APPLICATION_JSON_VALUE)

public class InventoryController {

    private static final Logger log = LoggerFactory.getLogger(InventoryController.class);
    private static final int MAX_BULK_SIZE = 100;
    private static final int MAX_CSV_BYTES = 5 * 1024 * 1024; // 5 MB

    private final InventoryService inventoryService;
    private final QueryDialect queryDialect;
    private final BulkDataImporter bulkDataImporter;
    private final InventoryRepository inventoryRepository;
    private final com.ai.inventory.repository.StockPositionRepository stockPositionRepository;
    private final CatalogCacheService catalogCacheService;
    private final RestClient catalogRestClient;
    private final String catalogServiceUrl;
    private final com.ai.inventory.service.AuditService auditService;

    @Autowired
    public InventoryController(
            InventoryService inventoryService,
            QueryDialect queryDialect,
            BulkDataImporter bulkDataImporter,
            InventoryRepository inventoryRepository,
            @Autowired(required = false) com.ai.inventory.repository.StockPositionRepository stockPositionRepository,
            @Autowired(required = false) CatalogCacheService catalogCacheService,
            @Autowired(required = false) RestClient.Builder restClientBuilder,
            @Value("${catalog.service.url:http://localhost:8082}") String catalogServiceUrl,
            @Autowired(required = false) com.ai.inventory.service.AuditService auditService) {
        this.inventoryService = inventoryService;
        this.queryDialect = queryDialect;
        this.bulkDataImporter = bulkDataImporter;
        this.inventoryRepository = inventoryRepository;
        this.stockPositionRepository = stockPositionRepository;
        this.catalogCacheService = catalogCacheService;
        this.catalogRestClient = (restClientBuilder != null ? restClientBuilder : RestClient.builder()).build();
        this.catalogServiceUrl = catalogServiceUrl;
        this.auditService = auditService;
    }

    public InventoryController(
            InventoryService inventoryService,
            QueryDialect queryDialect,
            BulkDataImporter bulkDataImporter,
            InventoryRepository inventoryRepository,
            com.ai.inventory.repository.StockPositionRepository stockPositionRepository,
            CatalogCacheService catalogCacheService,
            RestClient.Builder restClientBuilder,
            String catalogServiceUrl) {
        this(inventoryService, queryDialect, bulkDataImporter, inventoryRepository, stockPositionRepository, catalogCacheService, restClientBuilder, catalogServiceUrl, null);
    }

    private void audit(String action, String entityId, String details) {
        if (auditService == null) {
            return;
        }
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.getName() != null) ? auth.getName() : "system";
        auditService.logEvent(actor, action, "INVENTORY", entityId, details);
    }

    public InventoryController(
            InventoryService inventoryService,
            QueryDialect queryDialect,
            BulkDataImporter bulkDataImporter,
            InventoryRepository inventoryRepository,
            com.ai.inventory.repository.StockPositionRepository stockPositionRepository) {
        this(inventoryService, queryDialect, bulkDataImporter, inventoryRepository, stockPositionRepository, null, null, "http://localhost:8082");
    }

    private Sort parseSortParam(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.ASC, "sku");
        }
        String[] parts = sort.split(",");
        String property = parts[0].trim();
        if (!List.of("sku", "quantity", "reorderThreshold", "warehouseLocation", "updatedAt").contains(property)) {
            property = "sku";
        }
        Sort.Direction direction = Sort.Direction.ASC;
        if (parts.length > 1 && "desc".equalsIgnoreCase(parts[1].trim())) {
            direction = Sort.Direction.DESC;
        }
        return Sort.by(direction, property);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<PagedResponse<InventoryItem>> getAllInventory(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String location,
            @RequestParam(required = false) Boolean lowStock,
            @RequestParam(required = false) String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        int validPage = Math.max(0, page);
        int validSize = Math.min(Math.max(1, size), 200);
        SqlInjectionDetector.logIfSuspicious(q, "q");
        log.debug("GET /api/inventory requested with q: {}, location: {}, lowStock: {}, sort: {}, page: {}, size: {}",
                q, location, lowStock, sort, validPage, validSize);

        Sort sortObj = parseSortParam(sort);
        Pageable pageable = PageRequest.of(validPage, validSize, sortObj);
        Page<InventoryItem> pagedResult = inventoryService.searchInventoryPaged(q, location, lowStock, pageable);

        return ResponseEntity.ok(PagedResponse.of(
                pagedResult.getContent(),
                pagedResult.getNumber(),
                pagedResult.getSize(),
                (int) pagedResult.getTotalElements()
        ));
    }

    @GetMapping("/summary")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<Map<String, Object>> getInventorySummary() {
        log.debug("GET /api/inventory/summary requested");
        InventorySummaryProjection summary = inventoryRepository.getPortfolioSummaryProjection();
        List<WarehouseSummaryProjection> warehouseSummary = inventoryRepository.getWarehouseSummaryProjections();
        long totalSkus = summary != null && summary.getTotalSkus() != null ? summary.getTotalSkus() : 0L;
        long totalQuantity = summary != null && summary.getTotalQuantity() != null ? summary.getTotalQuantity() : 0L;
        long lowStockCount = summary != null && summary.getLowStockCount() != null ? summary.getLowStockCount() : 0L;
        long outOfStockCount = summary != null && summary.getOutOfStockCount() != null ? summary.getOutOfStockCount() : 0L;
        long overstockedCount = summary != null && summary.getOverstockedCount() != null ? summary.getOverstockedCount() : 0L;

        Map<String, Object> responseMap = new HashMap<>();
        responseMap.put("totalSkus", totalSkus);
        responseMap.put("totalQuantity", totalQuantity);
        responseMap.put("lowStockCount", lowStockCount);
        responseMap.put("outOfStockCount", outOfStockCount);
        responseMap.put("overstockedCount", overstockedCount);
        responseMap.put("warehouseBreakdown", warehouseSummary != null ? warehouseSummary : List.of());

        if (catalogCacheService != null) {
            List<Map<String, Object>> catalogItems = catalogCacheService.getCatalogList(catalogRestClient, catalogServiceUrl);
            boolean cacheFresh = catalogCacheService.isCacheValid();
            if (catalogItems != null && !catalogItems.isEmpty()) {
                List<InventoryItem> activeItems = inventoryRepository.findAll();
                double totalValuation = 0.0;
                int pricedSkus = 0;
                Map<String, Double> categoryTotals = new HashMap<>();

                if (activeItems != null) {
                    for (InventoryItem item : activeItems) {
                        Map<String, Object> product = catalogCacheService.getCatalogProductBySku(item.getSku());
                        if (product != null && product.get("price") instanceof Number priceNum) {
                            double val = item.getQuantity() * priceNum.doubleValue();
                            totalValuation += val;
                            pricedSkus++;
                            String cat = product.get("category") != null ? String.valueOf(product.get("category")) : "General";
                            categoryTotals.merge(cat, val, Double::sum);
                        }
                    }
                }

                List<Map<String, Object>> categoryValuation = new ArrayList<>();
                categoryTotals.forEach((cat, val) -> categoryValuation.add(Map.of(
                        "category", cat,
                        "value", Math.round(val * 100.0) / 100.0
                )));

                responseMap.put("totalValuation", Math.round(totalValuation * 100.0) / 100.0);
                responseMap.put("pricedSkuCount", pricedSkus);
                responseMap.put("valuationStale", !cacheFresh);
                responseMap.put("categoryValuation", categoryValuation);
            } else {
                responseMap.put("totalValuation", null);
                responseMap.put("valuationStale", true);
                responseMap.put("categoryValuation", List.of());
            }
        }

        return ResponseEntity.ok(responseMap);
    }

    @GetMapping("/{sku}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<InventoryItem> getInventoryBySku(@PathVariable String sku) {
        log.debug("GET /api/inventory/{} requested", sku);
        return inventoryService.getInventoryBySku(sku)
                .map(item -> {
                    log.trace("Inventory item found for SKU {}: qty={}", sku, item.getQuantity());
                    return ResponseEntity.ok(item);
                })
                .orElseGet(() -> {
                    log.debug("Inventory item not found for SKU: {}", sku);
                    return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
                });
    }

    @PostMapping(produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR')")
    public ResponseEntity<InventoryItem> createInventoryItem(@Valid @RequestBody CreateInventoryItemRequest req) {
        log.info("POST /api/inventory requested for SKU: {}, Quantity: {}", req.sku(), req.quantity());
        InventoryItem item = new InventoryItem(req.sku(), req.quantity(), req.reorderThreshold(), req.warehouseLocation());
        InventoryItem created = inventoryService.createInventoryItem(item);
        audit("INVENTORY_CREATED", created.getSku(), "Created SKU qty=" + created.getQuantity());
        log.info("Inventory item created successfully for SKU: {}", created.getSku());
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping(value = "/{sku}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR')")
    public ResponseEntity<InventoryItem> updateInventoryItem(
            @PathVariable String sku,
            @Valid @RequestBody UpdateInventoryItemRequest req) {
        log.info("PUT /api/inventory/{} requested: reorderThreshold={}, location={}",
                sku, req.reorderThreshold(), req.warehouseLocation());
        InventoryItem updated = inventoryService.updateInventoryItem(sku, req.reorderThreshold(), req.warehouseLocation());
        audit("INVENTORY_UPDATED", sku, "Updated reorderThreshold=" + req.reorderThreshold() + ", location=" + req.warehouseLocation());
        log.info("Inventory item updated successfully for SKU: {}", sku);
        return ResponseEntity.ok(updated);
    }

    @PostMapping(value = "/bulk", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR')")
    public ResponseEntity<List<InventoryItem>> createInventoryBulk(@RequestBody List<InventoryItem> items) {
        int count = items != null ? items.size() : 0;
        log.info("POST /api/inventory/bulk requested with {} items", count);
        if (count > MAX_BULK_SIZE) {
            log.warn("Bulk creation request rejected: {} items exceeds maximum allowed threshold of {}", count, MAX_BULK_SIZE);
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        List<InventoryItem> created = inventoryService.createInventoryItemsBulk(items);
        audit("INVENTORY_BULK_CREATED", "bulk", "Created " + created.size() + " items");
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping(value = "/import/file", consumes = MediaType.MULTIPART_FORM_DATA_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Bulk import inventory records from CSV file via high-performance connection pooling")
    public ResponseEntity<BulkImportResult> importInventoryFile(@RequestParam("file") MultipartFile file) throws IOException {
        log.info("POST /api/inventory/import/file requested with filename: {}, size: {} bytes",
                file.getOriginalFilename(), file.getSize());
        if (file.getSize() > MAX_CSV_BYTES) {
            log.warn("CSV import file rejected: size {} bytes exceeds maximum allowed limit of {} bytes", file.getSize(), MAX_CSV_BYTES);
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        BulkImportResult result = bulkDataImporter.importFromCsvStream(file.getInputStream());
        audit("INVENTORY_IMPORTED", "file", "Imported CSV file " + file.getOriginalFilename());
        return ResponseEntity.ok(result);
    }

    @PostMapping(value = "/import/csv", consumes = MediaType.TEXT_PLAIN_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Bulk import inventory records from raw CSV text content via high-performance connection pooling")
    public ResponseEntity<BulkImportResult> importInventoryCsvText(@RequestBody String csvContent) {
        log.info("POST /api/inventory/import/csv requested with raw CSV string content");
        if (csvContent != null && csvContent.getBytes(java.nio.charset.StandardCharsets.UTF_8).length > MAX_CSV_BYTES) {
            log.warn("CSV raw text import rejected: content exceeds maximum allowed limit of {} bytes", MAX_CSV_BYTES);
            return ResponseEntity.status(HttpStatus.PAYLOAD_TOO_LARGE).build();
        }
        BulkImportResult result = bulkDataImporter.importFromCsvContent(csvContent);
        audit("INVENTORY_IMPORTED", "csv", "Imported raw CSV content");
        return ResponseEntity.ok(result);
    }

    @PostMapping("/{sku}/adjust")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR')")
    public ResponseEntity<InventoryItem> adjustStock(
            @PathVariable String sku,
            @Valid @RequestBody StockAdjustmentRequest req) {

        int quantityChange = req.quantityChange() != null ? req.quantityChange() : 0;
        String rawType = req.transactionType() != null && !req.transactionType().isBlank() ? req.transactionType() : "ADJUSTMENT";
        String transactionType = com.ai.inventory.model.StockTransactionType.fromStringOrThrow(rawType).name();
        String referenceId = req.referenceId() != null && !req.referenceId().isBlank() ? req.referenceId() : "SYSTEM";

        log.info("POST /api/inventory/{}/adjust requested: qtyChange={}, type={}, ref={}",
                sku, quantityChange, transactionType, referenceId);

        InventoryItem updated = inventoryService.adjustStock(sku, quantityChange, transactionType, referenceId);
        audit("STOCK_ADJUSTED", sku, "qtyChange=" + quantityChange + ", type=" + transactionType + ", ref=" + referenceId + ", newQty=" + updated.getQuantity());
        log.info("Stock adjusted successfully for SKU: {}. New Quantity: {}", sku, updated.getQuantity());
        return ResponseEntity.ok(updated);
    }

    @DeleteMapping("/{sku}")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Void> deleteInventoryItem(@PathVariable String sku) {
        log.info("DELETE /api/inventory/{} requested", sku);
        try {
            inventoryService.deleteInventoryItem(sku);
            audit("INVENTORY_DELETED", sku, "Deleted SKU " + sku);
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException e) {
            log.warn("Failed to delete inventory item for SKU: {}. Reason: {}", sku, e.getMessage());
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
    }

    @GetMapping("/{sku}/transactions")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<PagedResponse<StockTransaction>> getTransactions(
            @PathVariable String sku,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        log.debug("GET /api/inventory/{}/transactions requested, page: {}, size: {}", sku, page, size);
        List<StockTransaction> transactions = inventoryService.getTransactionsForSku(sku);
        int total = transactions.size();
        int fromIndex = Math.min(page * size, total);
        int toIndex = Math.min(fromIndex + size, total);
        List<StockTransaction> paged = transactions.subList(fromIndex, toIndex);

        return ResponseEntity.ok(PagedResponse.of(paged, page, size, total));
    }

    @GetMapping("/{sku}/locations")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<List<com.ai.inventory.model.StockPosition>> getMultiLocationStock(@PathVariable String sku) {
        log.debug("GET /api/inventory/{}/locations requested", sku);
        if (stockPositionRepository != null) {
            List<com.ai.inventory.model.StockPosition> positions = stockPositionRepository.findBySku(sku);
            return ResponseEntity.ok(positions);
        }
        return ResponseEntity.ok(List.of());
    }

    @PostMapping(value = "/transfers", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR')")
    @Operation(summary = "Transfer stock atomically between warehouse locations")
    public ResponseEntity<com.ai.inventory.dto.StockTransferResponse> transferStock(
            @Valid @RequestBody com.ai.inventory.dto.StockTransferRequest req) {
        log.info("POST /api/inventory/transfers requested: sku={}, from={}, to={}, qty={}",
                req.sku(), req.fromLocationId(), req.toLocationId(), req.quantity());
        com.ai.inventory.dto.StockTransferResponse response = inventoryService.transferStock(req);
        audit("STOCK_TRANSFERRED", req.sku(), "from=" + req.fromLocationId() + ", to=" + req.toLocationId() + ", qty=" + req.quantity());
        return ResponseEntity.ok(response);
    }

    @GetMapping("/database-info")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    public ResponseEntity<Map<String, Object>> getDatabaseInfo() {
        log.debug("GET /api/inventory/database-info requested");
        Map<String, Object> metadata = queryDialect.getDatabaseMetadata();
        return ResponseEntity.ok(metadata);
    }
}
