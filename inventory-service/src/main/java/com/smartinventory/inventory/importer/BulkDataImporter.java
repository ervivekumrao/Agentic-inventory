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

package com.smartinventory.inventory.importer;

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.dialect.QueryDialectFactory;
import com.smartinventory.inventory.dto.BulkImportResult;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.service.InventoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Technology-agnostic, high-performance bulk data importer utilizing connection pooling
 * and batch PreparedStatements (or InventoryService delta path when Spring-managed).
 */
@Service
public class BulkDataImporter {

    private static final Logger log = LoggerFactory.getLogger(BulkDataImporter.class);
    private static final int DEFAULT_BATCH_SIZE = 1000;
    private static final com.fasterxml.jackson.databind.ObjectMapper OBJECT_MAPPER = new com.fasterxml.jackson.databind.ObjectMapper()
            .registerModule(new com.fasterxml.jackson.datatype.jsr310.JavaTimeModule());

    private final DataSource dataSource;
    private final QueryDialectFactory dialectFactory;
    private final InventoryService inventoryService;

    @Autowired
    public BulkDataImporter(
            DataSource dataSource,
            @Autowired(required = false) QueryDialectFactory dialectFactory,
            @Autowired(required = false) InventoryService inventoryService) {
        this.dataSource = dataSource;
        this.dialectFactory = dialectFactory != null ? dialectFactory : new QueryDialectFactory();
        this.inventoryService = inventoryService;
    }

    public BulkDataImporter(DataSource dataSource, QueryDialectFactory dialectFactory) {
        this(dataSource, dialectFactory, null);
    }

    public BulkDataImporter(DataSource dataSource) {
        this(dataSource, null, null);
    }

    /**
     * Imports inventory items from CSV content using delta adjustments.
     *
     * @param inputStream CSV input stream
     * @return BulkImportResult summarizing processed count, errors, and execution time
     */
    public BulkImportResult importFromCsvStream(InputStream inputStream) {
        long startTime = System.currentTimeMillis();
        BulkImportResult result = new BulkImportResult();

        List<InventoryItem> items = parseCsvStream(inputStream, result);
        if (items.isEmpty()) {
            result.setSuccess(false);
            result.setMessage("No valid inventory items parsed from CSV input.");
            result.setDurationMs(System.currentTimeMillis() - startTime);
            return result;
        }

        if (inventoryService != null) {
            return executeServiceDeltaImport(items, startTime, result);
        }
        return executeBatchImport(items, startTime, result);
    }

    /**
     * Imports inventory items from raw CSV string content.
     */
    public BulkImportResult importFromCsvContent(String csvContent) {
        InputStream stream = new java.io.ByteArrayInputStream(csvContent.getBytes(StandardCharsets.UTF_8));
        return importFromCsvStream(stream);
    }

    /**
     * Bulk imports a collection of InventoryItem objects into the database.
     */
    public BulkImportResult importItemList(List<InventoryItem> items) {
        long startTime = System.currentTimeMillis();
        BulkImportResult result = new BulkImportResult();
        if (inventoryService != null) {
            return executeServiceDeltaImport(items, startTime, result);
        }
        return executeBatchImport(items, startTime, result);
    }

    private BulkImportResult executeServiceDeltaImport(List<InventoryItem> items, long startTime, BulkImportResult result) {
        result.setTotalRecords(items.size());
        int totalImported = 0;
        int totalFailed = 0;

        for (InventoryItem item : items) {
            try {
                inventoryService.applyImportItem(item, "CSV_IMPORT");
                totalImported++;
            } catch (Exception e) {
                totalFailed++;
                result.addError("SKU " + item.getSku() + ": " + e.getMessage());
                log.warn("CSV import row rejected for SKU {}: {}", item.getSku(), e.getMessage());
            }
        }

        long duration = System.currentTimeMillis() - startTime;
        result.setDurationMs(duration);
        result.setImportedRecords(totalImported);
        result.setFailedRecords(totalFailed);
        result.setSuccess(totalFailed == 0 && result.getErrors().isEmpty());
        result.setMessage(String.format("Successfully bulk imported %d of %d items in %d ms",
                totalImported, items.size(), duration));
        return result;
    }

    private BulkImportResult executeBatchImport(List<InventoryItem> items, long startTime, BulkImportResult result) {
        result.setTotalRecords(items.size());

        try (Connection connection = dataSource.getConnection()) {
            connection.setAutoCommit(false);
            String dbProductName = connection.getMetaData().getDatabaseProductName();
            log.info("Connection pool link acquired for bulk import. Target Database: {}, Total Records: {}", dbProductName, items.size());

            Map<String, Integer> existingQuantities = fetchExistingQuantities(connection, items);

            String sql = buildUpsertSql(dbProductName);
            String txSql = "INSERT INTO stock_transactions (sku, quantity_change, transaction_type, reference_id, created_by, source, timestamp) VALUES (?, ?, 'IMPORT_ADJUSTMENT', 'CSV_IMPORT', 'SYSTEM', 'CSV_IMPORT', CURRENT_TIMESTAMP)";
            String outboxSql = "INSERT INTO outbox_events (aggregate_type, aggregate_id, event_type, payload, status, created_at) VALUES ('INVENTORY', ?, 'IMPORTED', ?, 'PENDING', CURRENT_TIMESTAMP)";

            int totalImported = 0;
            int totalFailed = 0;

            try (PreparedStatement pstmt = connection.prepareStatement(sql);
                 PreparedStatement txPstmt = connection.prepareStatement(txSql);
                 PreparedStatement outboxPstmt = connection.prepareStatement(outboxSql)) {
                int count = 0;
                int txCount = 0;
                for (InventoryItem item : items) {
                    int qty = item.getQuantity() != null ? item.getQuantity() : 0;
                    pstmt.setString(1, item.getSku());
                    pstmt.setInt(2, qty);
                    pstmt.setInt(3, item.getReorderThreshold() != null ? item.getReorderThreshold() : 10);
                    pstmt.setString(4, item.getWarehouseLocation() != null ? item.getWarehouseLocation() : "Central-Hub");
                    pstmt.addBatch();

                    int existingQty = existingQuantities.getOrDefault(item.getSku(), 0);
                    int delta = qty - existingQty;

                    if (delta != 0) {
                        txPstmt.setString(1, item.getSku());
                        txPstmt.setInt(2, delta);
                        txPstmt.addBatch();
                        txCount++;
                    }

                    String payload;
                    try {
                        payload = OBJECT_MAPPER.writeValueAsString(new com.smartinventory.inventory.kafka.StockUpdateEvent(item.getSku(), qty, "IMPORTED"));
                    } catch (Exception e) {
                        throw new IllegalStateException("Failed to serialize StockUpdateEvent payload for SKU: " + item.getSku(), e);
                    }
                    outboxPstmt.setString(1, item.getSku());
                    outboxPstmt.setString(2, payload);
                    outboxPstmt.addBatch();

                    count++;

                    if (count % DEFAULT_BATCH_SIZE == 0) {
                        int[] batchResults = pstmt.executeBatch();
                        if (txCount > 0) {
                            txPstmt.executeBatch();
                            txCount = 0;
                        }
                        outboxPstmt.executeBatch();
                        connection.commit();
                        totalImported += countBatchSuccesses(batchResults);
                        log.debug("Committed batch of {} items. Cumulative total: {}", count, totalImported);
                    }
                }

                if (count % DEFAULT_BATCH_SIZE != 0) {
                    int[] batchResults = pstmt.executeBatch();
                    if (txCount > 0) {
                        txPstmt.executeBatch();
                    }
                    outboxPstmt.executeBatch();
                    connection.commit();
                    totalImported += countBatchSuccesses(batchResults);
                }
            } catch (SQLException e) {
                log.error("❌ Error executing batch insert. Rolling back transaction: {}", e.getMessage(), e);
                connection.rollback();
                totalFailed = items.size() - totalImported;
                result.addError("Batch transaction failed and rolled back: " + e.getMessage());
            }

            long duration = System.currentTimeMillis() - startTime;
            result.setDurationMs(duration);
            result.setImportedRecords(totalImported);
            result.setFailedRecords(totalFailed);
            result.setSuccess(totalFailed == 0);
            result.setMessage(String.format("Successfully bulk imported %d of %d items in %d ms",
                    totalImported, items.size(), duration));

            log.info("✅ Bulk Import finished: {} imported, {} failed in {} ms", totalImported, totalFailed, duration);
            return result;

        } catch (SQLException e) {
            log.error("❌ Database Connection Error during bulk import", e);
            result.setSuccess(false);
            result.setMessage("Database connection error: " + e.getMessage());
            result.setDurationMs(System.currentTimeMillis() - startTime);
            return result;
        }
    }

    private Map<String, Integer> fetchExistingQuantities(Connection connection, List<InventoryItem> items) {
        Map<String, Integer> map = new HashMap<>();
        if (items == null || items.isEmpty()) {
            return map;
        }

        List<String> skus = items.stream()
                .map(InventoryItem::getSku)
                .filter(sku -> sku != null && !sku.isBlank())
                .distinct()
                .collect(Collectors.toList());

        int chunkSize = 500;
        for (int i = 0; i < skus.size(); i += chunkSize) {
            List<String> chunk = skus.subList(i, Math.min(i + chunkSize, skus.size()));
            StringBuilder sql = new StringBuilder("SELECT sku, quantity FROM inventory_items WHERE sku IN (");
            for (int j = 0; j < chunk.size(); j++) {
                if (j > 0) sql.append(",");
                sql.append("?");
            }
            sql.append(")");

            try (PreparedStatement pstmt = connection.prepareStatement(sql.toString())) {
                for (int j = 0; j < chunk.size(); j++) {
                    pstmt.setString(j + 1, chunk.get(j));
                }
                try (ResultSet rs = pstmt.executeQuery()) {
                    while (rs.next()) {
                        map.put(rs.getString("sku"), rs.getInt("quantity"));
                    }
                }
            } catch (SQLException e) {
                log.warn("Could not fetch existing quantities for bulk import delta calculation: {}", e.getMessage());
            }
        }
        return map;
    }

    private String buildUpsertSql(String dbProductName) {
        String pName = dbProductName != null ? dbProductName.toLowerCase() : "";
        DatabaseType dbType = DatabaseType.POSTGRESQL;
        if (pName.contains("mysql") || pName.contains("mariadb")) {
            dbType = DatabaseType.MYSQL;
        } else if (pName.contains("sql server") || pName.contains("microsoft")) {
            dbType = DatabaseType.MSSQL;
        } else if (pName.contains("oracle")) {
            dbType = DatabaseType.ORACLE;
        } else if (pName.contains("db2")) {
            dbType = DatabaseType.DB2;
        }

        return dialectFactory.getDialect(dbType).getBulkUpsertItemSql();
    }

    private List<InventoryItem> parseCsvStream(InputStream inputStream, BulkImportResult result) {
        List<InventoryItem> items = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream, StandardCharsets.UTF_8))) {
            String headerLine = reader.readLine();
            if (headerLine == null) {
                return items;
            }

            String[] headers = headerLine.split(",");
            int skuIdx = -1, qtyIdx = -1, thresholdIdx = -1, warehouseIdx = -1;

            for (int i = 0; i < headers.length; i++) {
                String h = headers[i].trim().toLowerCase();
                if (h.equalsIgnoreCase("sku")) skuIdx = i;
                else if (h.equalsIgnoreCase("quantity") || h.equalsIgnoreCase("qty")) qtyIdx = i;
                else if (h.equalsIgnoreCase("reorder_threshold") || h.equalsIgnoreCase("reorderthreshold") || h.equalsIgnoreCase("threshold")) thresholdIdx = i;
                else if (h.equalsIgnoreCase("warehouse_location") || h.equalsIgnoreCase("warehouselocation") || h.equalsIgnoreCase("warehouse")) warehouseIdx = i;
            }

            if (skuIdx == -1) {
                result.addError("CSV Header missing required 'sku' column.");
                return items;
            }

            String line;
            int lineNumber = 1;
            while ((line = reader.readLine()) != null) {
                lineNumber++;
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) {
                    continue;
                }

                String[] tokens = line.split(",");
                if (tokens.length <= skuIdx) {
                    result.addError("Line " + lineNumber + ": Insufficient columns");
                    continue;
                }

                String sku = tokens[skuIdx].trim();
                if (sku.isEmpty()) {
                    result.addError("Line " + lineNumber + ": SKU cannot be empty");
                    continue;
                }

                int qty = 0;
                try {
                    qty = (qtyIdx != -1 && tokens.length > qtyIdx && !tokens[qtyIdx].trim().isEmpty())
                            ? Integer.parseInt(tokens[qtyIdx].trim()) : 0;
                } catch (NumberFormatException e) {
                    result.addError("Line " + lineNumber + ": Invalid quantity format: " + tokens[qtyIdx]);
                    continue;
                }

                if (qty < 0) {
                    result.addError("Line " + lineNumber + ": Quantity cannot be negative: " + qty);
                    continue;
                }

                int threshold = 10;
                try {
                    threshold = (thresholdIdx != -1 && tokens.length > thresholdIdx && !tokens[thresholdIdx].trim().isEmpty())
                            ? Integer.parseInt(tokens[thresholdIdx].trim()) : 10;
                } catch (NumberFormatException e) {
                    result.addError("Line " + lineNumber + ": Invalid reorder threshold format: " + tokens[thresholdIdx]);
                    continue;
                }

                String warehouse = (warehouseIdx != -1 && tokens.length > warehouseIdx && !tokens[warehouseIdx].trim().isEmpty())
                        ? tokens[warehouseIdx].trim() : "Central-Hub";

                items.add(new InventoryItem(sku, qty, threshold, warehouse));
            }

        } catch (Exception e) {
            log.error("Error parsing CSV stream", e);
            result.addError("CSV Parse Error: " + e.getMessage());
        }

        return items;
    }

    private int countBatchSuccesses(int[] batchResults) {
        int count = 0;
        for (int res : batchResults) {
            if (res >= 0 || res == Statement.SUCCESS_NO_INFO) {
                count++;
            }
        }
        return count;
    }
}
