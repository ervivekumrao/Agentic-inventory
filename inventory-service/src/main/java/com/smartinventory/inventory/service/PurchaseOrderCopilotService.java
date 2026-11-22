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
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.PurchaseOrderRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * AI Purchase Order Copilot Service:
 * Evaluates current stock positions against safety stock thresholds and demand forecasts
 * to generate structured, human-approvable draft Purchase Orders with open PO netting.
 */
@Service
public class PurchaseOrderCopilotService {

    private static final Logger log = LoggerFactory.getLogger(PurchaseOrderCopilotService.class);

    private final InventoryRepository inventoryRepository;
    private final SalesHistoryAggregationService salesHistoryAggregationService;
    private final PurchaseOrderRepository purchaseOrderRepository;

    @Autowired
    public PurchaseOrderCopilotService(
            InventoryRepository inventoryRepository,
            SalesHistoryAggregationService salesHistoryAggregationService,
            @Autowired(required = false) PurchaseOrderRepository purchaseOrderRepository) {
        this.inventoryRepository = inventoryRepository;
        this.salesHistoryAggregationService = salesHistoryAggregationService;
        this.purchaseOrderRepository = purchaseOrderRepository;
    }

    /**
     * Generates a human-approvable draft Purchase Order for all SKUs below reorder threshold or low safety stock,
     * netting out existing open purchase orders.
     */
    @Transactional(readOnly = true)
    public PurchaseOrderDraftDto generateDraftPurchaseOrder() {
        log.info("AI Purchase Order Copilot evaluating stock levels for reorder draft generation...");
        List<InventoryItem> items = inventoryRepository.findAll();
        List<PurchaseOrderItemDraft> orderItems = new ArrayList<>();

        Map<String, Integer> openPoQuantitiesBySku = getOpenPoQuantitiesBySku();

        long totalReorderUnits = 0;

        for (InventoryItem item : items) {
            int currentQty = item.getQuantity();
            int reorderPoint = item.getReorderThreshold();
            int openPoQty = openPoQuantitiesBySku.getOrDefault(item.getSku().toUpperCase(), 0);

            int netEffectiveStock = currentQty + openPoQty;

            if (netEffectiveStock <= reorderPoint) {
                // Calculate 30-day sales velocity
                var salesHistory = salesHistoryAggregationService.getSalesHistoryForSku(item.getSku(), 30);
                long thirtyDaySales = salesHistory.totalUnitsSold();
                double avgDailySales = thirtyDaySales / 30.0;

                int leadTimeDays = 7;
                // Forecast-grounded target stock level
                int targetStock = (int) Math.max(reorderPoint * 3L, Math.round(avgDailySales * leadTimeDays * 1.5) + 20);
                int rawOrderQty = targetStock - netEffectiveStock;
                int recommendedOrderQty = rawOrderQty > 0 ? Math.max(10, rawOrderQty) : 0;

                if (recommendedOrderQty > 0) {
                    orderItems.add(new PurchaseOrderItemDraft(
                            item.getSku(),
                            item.getWarehouseLocation(),
                            currentQty,
                            reorderPoint,
                            recommendedOrderQty,
                            leadTimeDays,
                            openPoQty > 0 ? "FORECAST_STOCKOUT_PREVENTION_OPEN_PO_NETTED" : "FORECAST_GROUNDED_STOCKOUT_PREVENTION"
                    ));
                    totalReorderUnits += recommendedOrderQty;
                }
            }
        }

        String poNumber = "PO-DRAFT-" + Instant.now().toEpochMilli();
        log.info("AI Purchase Order Copilot generated draft {} with {} line items (total units: {})",
                poNumber, orderItems.size(), totalReorderUnits);

        return new PurchaseOrderDraftDto(
                poNumber,
                Instant.now(),
                "PENDING_HUMAN_APPROVAL",
                orderItems.size(),
                totalReorderUnits,
                orderItems
        );
    }

    private Map<String, Integer> getOpenPoQuantitiesBySku() {
        Map<String, Integer> map = new HashMap<>();
        if (purchaseOrderRepository == null) {
            return map;
        }
        try {
            List<PurchaseOrder> openOrders = purchaseOrderRepository.findByStatusIn(
                    List.of(PurchaseOrder.STATUS_DRAFT, PurchaseOrder.STATUS_PENDING_APPROVAL, PurchaseOrder.STATUS_APPROVED)
            );
            if (openOrders != null) {
                for (PurchaseOrder po : openOrders) {
                    if (po.getItems() != null) {
                        for (PurchaseOrderItem lineItem : po.getItems()) {
                            if (lineItem.getSku() != null) {
                                String sku = lineItem.getSku().toUpperCase();
                                int qty = lineItem.getOrderedQuantity() != null ? lineItem.getOrderedQuantity() : 0;
                                map.put(sku, map.getOrDefault(sku, 0) + qty);
                            }
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.warn("Could not retrieve open purchase orders for netting: {}", e.getMessage());
        }
        return map;
    }

    public record PurchaseOrderItemDraft(
            String sku,
            String warehouseLocation,
            int currentQuantity,
            int reorderThreshold,
            int recommendedOrderQuantity,
            int estimatedLeadTimeDays,
            String reorderReason
    ) {}

    public record PurchaseOrderDraftDto(
            String purchaseOrderNumber,
            Instant createdAt,
            String status,
            int totalLineItems,
            long totalUnitsToOrder,
            List<PurchaseOrderItemDraft> lineItems
    ) {}
}
