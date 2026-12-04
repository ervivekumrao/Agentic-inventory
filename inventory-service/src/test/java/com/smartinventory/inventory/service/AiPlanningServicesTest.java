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

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.PurchaseOrder;
import com.smartinventory.inventory.model.PurchaseOrderItem;
import com.smartinventory.inventory.model.StockTransaction;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AiPlanningServicesTest {

    @Mock
    private InventoryRepository inventoryRepository;

    @Mock
    private StockTransactionRepository transactionRepository;

    @Mock
    private PurchaseOrderRepository purchaseOrderRepository;

    @Test
    void salesHistoryAggregationService_aggregatesDailySalesAndSufficiency() {
        StockTransaction sale1 = new StockTransaction("SKU-HIST-1", -4, "SALE", "ORD-1");
        sale1.setTimestamp(Instant.now().minus(1, ChronoUnit.DAYS));
        StockTransaction claim = new StockTransaction("SKU-HIST-1", -3, "RESERVATION_CLAIM", "RES-1");
        claim.setTimestamp(Instant.now());
        StockTransaction restock = new StockTransaction("SKU-HIST-1", 20, "IN", "PO-1");
        restock.setTimestamp(Instant.now());

        when(transactionRepository.findBySkuAndTimestampAfterOrderByTimestampAsc(eq("SKU-HIST-1"), any(Instant.class)))
                .thenReturn(List.of(sale1, claim, restock));

        SalesHistoryAggregationService service = new SalesHistoryAggregationService(transactionRepository);
        var dto = service.getSalesHistoryForSku("SKU-HIST-1", 7);

        assertEquals("SKU-HIST-1", dto.sku());
        assertEquals(7, dto.periodDays());
        assertEquals(3, dto.transactionCount());
        assertEquals(7L, dto.totalUnitsSold());
        assertFalse(dto.hasSufficientData());
        assertEquals(7, dto.dailyHistory().size());
    }

    @Test
    void purchaseOrderCopilotService_generatesDraftAndNetsOpenOrders() {
        InventoryItem lowUnnetted = new InventoryItem("SKU-LOW-1", 2, 10, "WH-1");
        InventoryItem lowPartiallyNetted = new InventoryItem("SKU-LOW-2", 4, 15, "WH-2");
        InventoryItem healthy = new InventoryItem("SKU-OK", 80, 10, "WH-1");

        PurchaseOrder openPo = new PurchaseOrder("PO-OPEN-1", "SUP-1");
        openPo.setStatus(PurchaseOrder.STATUS_APPROVED);
        openPo.addItem(new PurchaseOrderItem("SKU-LOW-2", 5, 10.0));

        when(inventoryRepository.findAll()).thenReturn(List.of(lowUnnetted, lowPartiallyNetted, healthy));
        when(purchaseOrderRepository.findByStatusIn(anyList())).thenReturn(List.of(openPo));
        when(transactionRepository.findBySkuAndTimestampAfterOrderByTimestampAsc(any(), any()))
                .thenReturn(List.of());

        SalesHistoryAggregationService salesService = new SalesHistoryAggregationService(transactionRepository);
        PurchaseOrderCopilotService copilot = new PurchaseOrderCopilotService(
                inventoryRepository, salesService, purchaseOrderRepository);

        var draft = copilot.generateDraftPurchaseOrder();

        assertEquals("PENDING_HUMAN_APPROVAL", draft.status());
        assertEquals(2, draft.totalLineItems());
        assertTrue(draft.totalUnitsToOrder() > 0);
        assertEquals("FORECAST_GROUNDED_STOCKOUT_PREVENTION", draft.lineItems().get(0).reorderReason());
        assertEquals("FORECAST_STOCKOUT_PREVENTION_OPEN_PO_NETTED", draft.lineItems().get(1).reorderReason());
    }

    @Test
    void deadStockAdvisorService_flagsSlowMovingHighStockAndRecommendsMarkdownOrTransfer() {
        InventoryItem slowHigh = new InventoryItem("SKU-DEAD-HIGH", 90, 10, "WH-NORTH");
        InventoryItem slowMedium = new InventoryItem("SKU-DEAD-MED", 40, 10, "WH-SOUTH");
        InventoryItem activeSeller = new InventoryItem("SKU-FAST", 50, 10, "WH-NORTH");

        StockTransaction fastSale = new StockTransaction("SKU-FAST", -10, "SALE", "ORD-FAST");
        fastSale.setTimestamp(Instant.now());

        when(inventoryRepository.findAll()).thenReturn(List.of(slowHigh, slowMedium, activeSeller));
        when(transactionRepository.findBySkuAndTimestampAfterOrderByTimestampAsc(eq("SKU-DEAD-HIGH"), any()))
                .thenReturn(List.of());
        when(transactionRepository.findBySkuAndTimestampAfterOrderByTimestampAsc(eq("SKU-DEAD-MED"), any()))
                .thenReturn(List.of());
        when(transactionRepository.findBySkuAndTimestampAfterOrderByTimestampAsc(eq("SKU-FAST"), any()))
                .thenReturn(List.of(fastSale));

        SalesHistoryAggregationService salesService = new SalesHistoryAggregationService(transactionRepository);
        DeadStockAdvisorService advisor = new DeadStockAdvisorService(inventoryRepository, salesService);

        var report = advisor.analyzeDeadStock();

        assertEquals(2, report.flaggedSkuCount());
        assertEquals("MARKDOWN_AND_TRANSFER_TO_CENTRAL_HUB", report.recommendations().get(0).recommendedAction());
        assertEquals(30, report.recommendations().get(0).recommendedDiscountPercentage());
        assertEquals("APPLY_MARKDOWN_DISCOUNT", report.recommendations().get(1).recommendedAction());
        assertEquals(15, report.recommendations().get(1).recommendedDiscountPercentage());
    }
}
