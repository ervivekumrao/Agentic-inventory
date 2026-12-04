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

package com.smartinventory.integration.inventory;

import com.smartinventory.integration.support.AbstractDatabaseIT;
import com.smartinventory.inventory.InventoryApplication;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import com.smartinventory.inventory.service.InventoryReservationService;
import com.smartinventory.inventory.service.InventoryService;
import com.smartinventory.inventory.service.StockReconciliationService;
import com.smartinventory.inventory.service.StockReconciliationService.ReconciliationReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(classes = InventoryApplication.class)
class ReconciliationIT extends AbstractDatabaseIT {

    @Autowired
    private InventoryService inventoryService;

    @Autowired
    private InventoryReservationService reservationService;

    @Autowired
    private StockReconciliationService reconciliationService;

    @Autowired
    private InventoryRepository inventoryRepository;

    @Autowired
    private InventoryReservationRepository reservationRepository;

    @Autowired
    private InventoryReservationUnitRepository unitRepository;

    @Autowired
    private StockTransactionRepository transactionRepository;

    @Autowired
    private OutboxEventRepository outboxEventRepository;

    @Autowired
    private com.smartinventory.inventory.importer.BulkDataImporter bulkDataImporter;

    @Autowired
    private com.smartinventory.inventory.repository.StockPositionRepository stockPositionRepository;

    @Autowired
    private com.smartinventory.inventory.repository.PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    private com.smartinventory.inventory.service.AiAgentService aiAgentService;

    private static final String SKU = "RECON-SKU-10";

    @BeforeEach
    void setUp() {
        unitRepository.deleteAllInBatch();
        reservationRepository.deleteAllInBatch();
        outboxEventRepository.deleteAllInBatch();
        transactionRepository.deleteAllInBatch();
        stockPositionRepository.deleteAllInBatch();
        purchaseOrderRepository.deleteAll();
        inventoryRepository.deleteAllInBatch();
    }

    @Test
    void happyPathReserveAdjustRejectClaim_leavesZeroDrift() {
        inventoryService.createInventoryItem(new InventoryItem(SKU, 10, 2, "WH-RECON"));

        String reservationId = "RES-RECON-1";
        reservationService.reserveStock(SKU, 5, reservationId, 300);

        // Attempt to reduce stock by 8 (would leave 2 < 5 reserved): must be rejected
        assertThrows(IllegalArgumentException.class,
                () -> inventoryService.adjustStock(SKU, -8, "ADJUSTMENT", "AUDIT-BAD"));

        // Valid reduction by 2 (leaves 8 total stock, 3 unreserved + 5 reserved): must succeed
        InventoryItem adjusted = inventoryService.adjustStock(SKU, -2, "ADJUSTMENT", "AUDIT-OK");
        assertEquals(8, adjusted.getQuantity() + adjusted.getReservedQuantity());

        // Claiming all 5 reserved units must succeed cleanly without master-stock insufficiency
        assertTrue(reservationService.claimReservation(reservationId));

        InventoryItem finalItem = inventoryRepository.findBySku(SKU).orElseThrow();
        assertEquals(3, finalItem.getQuantity());

        ReconciliationReport report = reconciliationService.reconcileAll();
        assertEquals("HEALTHY", report.status());
        assertEquals(0, report.driftedSkus());
        assertEquals(0L, report.totalDriftUnits());
        assertEquals(0, reconciliationService.getDriftedSkuCount());
        assertEquals(0L, reconciliationService.getTotalDriftUnits());
    }

    @Test
    void manualMasterUpdateBypassingLedger_reportsDriftViaServiceAndGauge() {
        inventoryService.createInventoryItem(new InventoryItem(SKU, 10, 2, "WH-RECON"));

        InventoryItem directEdit = inventoryRepository.findBySku(SKU).orElseThrow();
        directEdit.setQuantity(14);
        inventoryRepository.save(directEdit);

        ReconciliationReport report = reconciliationService.reconcileAll();
        assertEquals("DRIFT_DETECTED", report.status());
        assertEquals(1, report.driftedSkus());
        assertEquals(4L, report.totalDriftUnits());
        assertEquals(1, reconciliationService.getDriftedSkuCount());
        assertEquals(4L, reconciliationService.getTotalDriftUnits());
    }

    @Test
    void csvImportDelta_unchangedReimportWritesZeroLedgerRowsAndKeepsParity() {
        String csvV1 = "sku,quantity,reorder_threshold,warehouse_location\nCSV-DELTA-1,20,5,WH-1\n";
        var first = bulkDataImporter.importFromCsvContent(csvV1);
        assertTrue(first.isSuccess());
        assertEquals(1, transactionRepository.findBySku("CSV-DELTA-1").size());
        assertEquals("IMPORT_ADJUSTMENT", transactionRepository.findBySku("CSV-DELTA-1").get(0).getTransactionType());

        // Re-importing identical CSV must write ZERO additional ledger rows
        var second = bulkDataImporter.importFromCsvContent(csvV1);
        assertTrue(second.isSuccess());
        assertEquals(1, transactionRepository.findBySku("CSV-DELTA-1").size());

        // Importing updated quantity (20 -> 35) writes a single +15 IMPORT_ADJUSTMENT delta
        String csvV2 = "sku,quantity,reorder_threshold,warehouse_location\nCSV-DELTA-1,35,5,WH-1\n";
        var third = bulkDataImporter.importFromCsvContent(csvV2);
        assertTrue(third.isSuccess());

        var txs = transactionRepository.findBySku("CSV-DELTA-1");
        assertEquals(2, txs.size());
        assertEquals(15, txs.get(1).getQuantityChange());
        assertEquals("IMPORT_ADJUSTMENT", txs.get(1).getTransactionType());

        InventoryItem finalItem = inventoryRepository.findBySku("CSV-DELTA-1").orElseThrow();
        assertEquals(35, finalItem.getQuantity());
        var pos = stockPositionRepository.findBySkuAndLocationIdAndLotId("CSV-DELTA-1", "WH-1", "DEFAULT").orElseThrow();
        assertEquals(35, pos.getOnHandQuantity());

        ReconciliationReport report = reconciliationService.reconcileAll();
        assertEquals("HEALTHY", report.status());
        assertEquals(0, report.driftedSkus());
    }

    @Test
    void softDelete_blocksActiveReservationsAndOpenPo_hidesFromLists_andRestoresOnRecreate() {
        String sku = "SOFT-DEL-1";
        inventoryService.createInventoryItem(new InventoryItem(sku, 15, 3, "WH-SOFT"));

        // 1. Active reservation blocks soft delete
        String resId = "RES-SOFT-1";
        reservationService.reserveStock(sku, 2, resId, 300);
        assertThrows(IllegalStateException.class, () -> inventoryService.deleteInventoryItem(sku));
        assertTrue(inventoryRepository.findBySku(sku).isPresent());
        reservationService.releaseReservation(resId);

        // 2. Open PO line blocks soft delete
        com.smartinventory.inventory.model.PurchaseOrder po =
                new com.smartinventory.inventory.model.PurchaseOrder("PO-SOFT-1", "SUP-SOFT");
        po.setStatus(com.smartinventory.inventory.model.PurchaseOrder.STATUS_APPROVED);
        po.addItem(new com.smartinventory.inventory.model.PurchaseOrderItem(sku, 5, 10.0));
        purchaseOrderRepository.save(po);
        assertThrows(IllegalStateException.class, () -> inventoryService.deleteInventoryItem(sku));
        po.setStatus(com.smartinventory.inventory.model.PurchaseOrder.STATUS_RECEIVED);
        purchaseOrderRepository.save(po);

        // 3. Soft delete succeeds, marks deleted_at, and hides SKU from lists/lookups
        inventoryService.deleteInventoryItem(sku);
        assertTrue(inventoryRepository.findBySku(sku).isEmpty());
        assertFalse(inventoryRepository.existsBySku(sku));
        assertTrue(inventoryService.getAllInventory().stream().noneMatch(i -> sku.equals(i.getSku())));
        InventoryItem softDeletedRow = inventoryRepository.findBySkuIncludingDeleted(sku).orElseThrow();
        assertNotNull(softDeletedRow.getDeletedAt());
        assertEquals(0, softDeletedRow.getQuantity());

        // 4. Re-creating same SKU restores the row cleanly with zero reconciliation drift
        InventoryItem restored = inventoryService.createInventoryItem(new InventoryItem(sku, 25, 4, "WH-RESTORED"));
        assertNull(restored.getDeletedAt());
        assertEquals(25, restored.getQuantity());
        assertTrue(inventoryRepository.findBySku(sku).isPresent());

        ReconciliationReport report = reconciliationService.reconcileAll();
        assertEquals("HEALTHY", report.status());
        assertEquals(0, report.driftedSkus());
    }

    @Test
    void multiLocationTransfer_leavesTotalsUnchangedSharesReferenceIdAndKeepsZeroDrift() {
        String sku = "XFER-SKU-1";
        inventoryService.createInventoryItem(new InventoryItem(sku, 25, 5, "WH-1"));

        var transferRes = inventoryService.transferStock(
                new com.smartinventory.inventory.dto.StockTransferRequest(sku, "WH-1", "WH-2", 10, "DEFAULT", "XFER-IT-1"));

        assertEquals(10, transferRes.transferredQuantity());
        assertEquals(15, transferRes.fromRemainingQuantity());
        assertEquals(10, transferRes.toNewQuantity());
        assertEquals(25, transferRes.totalItemQuantity());
        assertEquals("XFER-IT-1", transferRes.referenceId());

        InventoryItem master = inventoryRepository.findBySku(sku).orElseThrow();
        assertEquals(25, master.getQuantity());
        assertEquals(25L, stockPositionRepository.sumOnHandBySku(sku));
        assertEquals(15, stockPositionRepository.findBySkuAndLocationIdAndLotId(sku, "WH-1", "DEFAULT").orElseThrow().getOnHandQuantity());
        assertEquals(10, stockPositionRepository.findBySkuAndLocationIdAndLotId(sku, "WH-2", "DEFAULT").orElseThrow().getOnHandQuantity());

        var txs = transactionRepository.findBySku(sku);
        var transferTxs = txs.stream()
                .filter(t -> "TRANSFER_OUT".equals(t.getTransactionType()) || "TRANSFER_IN".equals(t.getTransactionType()))
                .toList();
        assertEquals(2, transferTxs.size());
        assertEquals("TRANSFER_OUT", transferTxs.get(0).getTransactionType());
        assertEquals(-10, transferTxs.get(0).getQuantityChange());
        assertEquals("TRANSFER_IN", transferTxs.get(1).getTransactionType());
        assertEquals(10, transferTxs.get(1).getQuantityChange());
        assertEquals("XFER-IT-1", transferTxs.get(0).getReferenceId());
        assertEquals("XFER-IT-1", transferTxs.get(1).getReferenceId());

        ReconciliationReport report = reconciliationService.reconcileAll();
        assertEquals("HEALTHY", report.status());
        assertEquals(0, report.driftedSkus());

        var aiReq = new com.smartinventory.inventory.dto.AiQueryRequest("Show details for XFER-SKU-1");
        aiAgentService.processQuery(aiReq);
        assertFalse(aiReq.getInventoryContext().isEmpty());
        assertEquals(25, aiReq.getInventoryContext().get(0).get("quantity"));
    }
}
