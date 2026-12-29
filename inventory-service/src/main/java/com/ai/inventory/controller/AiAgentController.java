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

import com.ai.inventory.dto.AiQueryRequest;
import com.ai.inventory.dto.AiQueryResponse;
import com.ai.inventory.service.AiAgentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping({"/api/v1/ai", "/api/ai"})
@Tag(name = "AI Agent", description = "AI Agent Assistant for Natural Language Inventory Queries & Operations")
public class AiAgentController {

    private static final Logger log = LoggerFactory.getLogger(AiAgentController.class);

    private final AiAgentService aiAgentService;
    private final com.ai.inventory.service.SalesHistoryAggregationService salesHistoryAggregationService;
    private final com.ai.inventory.service.PurchaseOrderCopilotService purchaseOrderCopilotService;
    private final com.ai.inventory.service.DeadStockAdvisorService deadStockAdvisorService;
    private com.ai.inventory.service.AuditService auditService;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setAuditService(com.ai.inventory.service.AuditService auditService) {
        this.auditService = auditService;
    }

    public AiAgentController(
            AiAgentService aiAgentService,
            com.ai.inventory.service.SalesHistoryAggregationService salesHistoryAggregationService,
            com.ai.inventory.service.PurchaseOrderCopilotService purchaseOrderCopilotService,
            com.ai.inventory.service.DeadStockAdvisorService deadStockAdvisorService) {
        this.aiAgentService = aiAgentService;
        this.salesHistoryAggregationService = salesHistoryAggregationService;
        this.purchaseOrderCopilotService = purchaseOrderCopilotService;
        this.deadStockAdvisorService = deadStockAdvisorService;
    }

    @PostMapping({"/query", "/agent/chat", "/inventory-assistant"})
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    @Operation(summary = "Chat with AI Inventory Agent", description = "Answers complex inventory questions, provides valuation, reorder recommendations, and human-like operational advice.")
    public ResponseEntity<AiQueryResponse> chatWithAgent(@Valid @RequestBody AiQueryRequest request) {
        log.info("AI Agent chat query received: '{}'", request.getQuery());
        AiQueryResponse response = aiAgentService.processQuery(request);
        log.info("AI Agent responded with risk level: {}", response.getRiskLevel());
        log.debug("AI Agent response answer snippet: {}", response.getAnswer() != null && response.getAnswer().length() > 80 ? response.getAnswer().substring(0, 80) + "..." : response.getAnswer());
        return ResponseEntity.ok(response);
    }

    @org.springframework.web.bind.annotation.GetMapping("/sales-history/{sku}")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER', 'ENTRY_OPERATOR', 'USER')")
    @Operation(summary = "Get Historical Sales Time-Series for SKU", description = "Aggregates daily sales transactions from immutable StockTransaction ledger for forecasting models.")
    public ResponseEntity<com.ai.inventory.service.SalesHistoryAggregationService.SalesHistoryDto> getSalesHistory(
            @org.springframework.web.bind.annotation.PathVariable("sku") String sku,
            @org.springframework.web.bind.annotation.RequestParam(name = "days", defaultValue = "30") int days) {
        log.info("Fetching sales transaction history for SKU: {}, days: {}", sku, days);
        var salesHistory = salesHistoryAggregationService.getSalesHistoryForSku(sku, days);
        return ResponseEntity.ok(salesHistory);
    }

    @org.springframework.web.bind.annotation.PostMapping("/copilot/purchase-order-draft")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Generate Draft Purchase Order", description = "Evaluates low stock items against sales velocity and generates a human-approvable draft Purchase Order.")
    public ResponseEntity<com.ai.inventory.service.PurchaseOrderCopilotService.PurchaseOrderDraftDto> generatePurchaseOrderDraft() {
        log.info("Generating Purchase Order draft via AI Copilot...");
        var draft = purchaseOrderCopilotService.generateDraftPurchaseOrder();
        if (auditService != null) {
            var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
            String actor = (auth != null && auth.getName() != null) ? auth.getName() : "system";
            auditService.logEvent(actor, "AI_PO_DRAFT_GENERATED", "PURCHASE_ORDER", "ai-draft",
                    "Generated human-approvable PO draft via AI Copilot");
        }
        return ResponseEntity.ok(draft);
    }

    @org.springframework.web.bind.annotation.GetMapping("/copilot/dead-stock-advisor")
    @PreAuthorize("hasAnyRole('ADMIN', 'MANAGER')")
    @Operation(summary = "Audit Dead Stock & Markdown Recommendations", description = "Audits slow-moving inventory items and produces recommended markdown percentages or warehouse transfers.")
    public ResponseEntity<com.ai.inventory.service.DeadStockAdvisorService.DeadStockReportDto> getDeadStockReport() {
        log.info("Auditing dead stock via AI Copilot...");
        var report = deadStockAdvisorService.analyzeDeadStock();
        return ResponseEntity.ok(report);
    }
}
