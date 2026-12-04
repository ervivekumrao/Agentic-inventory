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

import com.smartinventory.inventory.config.DownstreamResilienceConfig;
import com.smartinventory.inventory.dto.AiQueryRequest;
import com.smartinventory.inventory.dto.AiQueryResponse;
import com.smartinventory.inventory.dto.RuntimeConfigDto;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventorySummaryProjection;
import com.smartinventory.inventory.security.pii.PiiLogSanitizer;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class AiAgentService {

    private static final Logger log = LoggerFactory.getLogger(AiAgentService.class);

    private final InventoryRepository inventoryRepository;
    private final CatalogCacheService catalogCacheService;
    private final RuntimeConfigService runtimeConfigService;
    private final RestClient restClient;
    private final CircuitBreaker forecastingCircuitBreaker;
    private final Bulkhead forecastingBulkhead;

    @Value("${forecasting.service.url:http://localhost:8083}")
    private String forecastingServiceUrl;

    @Value("${catalog.service.url:http://localhost:8082}")
    private String catalogServiceUrl;

    @Value("${forecasting.service.api-key:${FORECASTING_API_KEY:}}")
    private String forecastingApiKey;

    @net.devh.boot.grpc.client.inject.GrpcClient("catalog-service")
    private com.smartinventory.catalog.grpc.v1.CatalogServiceGrpc.CatalogServiceBlockingStub catalogGrpcStub;

    @net.devh.boot.grpc.client.inject.GrpcClient("forecasting-service")
    private com.smartinventory.forecasting.grpc.v1.ForecastingServiceGrpc.ForecastingServiceBlockingStub forecastingGrpcStub;

    @Autowired(required = false)
    private com.smartinventory.inventory.repository.StockPositionRepository stockPositionRepository;

    @Autowired
    public AiAgentService(
            InventoryRepository inventoryRepository,
            CatalogCacheService catalogCacheService,
            RuntimeConfigService runtimeConfigService,
            @Autowired(required = false) RestClient.Builder restClientBuilder,
            @Autowired(required = false) CircuitBreakerRegistry circuitBreakerRegistry,
            @Autowired(required = false) BulkheadRegistry bulkheadRegistry) {
        this.inventoryRepository = inventoryRepository;
        this.catalogCacheService = catalogCacheService;
        this.runtimeConfigService = runtimeConfigService;
        this.forecastingCircuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker(DownstreamResilienceConfig.FORECASTING_CB)
                : DownstreamResilienceConfig.createDefaultCircuitBreakerRegistry().circuitBreaker(DownstreamResilienceConfig.FORECASTING_CB);
        this.forecastingBulkhead = bulkheadRegistry != null
                ? bulkheadRegistry.bulkhead(DownstreamResilienceConfig.FORECASTING_BULKHEAD)
                : DownstreamResilienceConfig.createDefaultBulkheadRegistry().bulkhead(DownstreamResilienceConfig.FORECASTING_BULKHEAD);

        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(5000);
        requestFactory.setReadTimeout(15000);
        RestClient.Builder builder = restClientBuilder != null ? restClientBuilder : RestClient.builder();
        this.restClient = builder
                .requestFactory(requestFactory)
                .build();
    }

    public AiAgentService(InventoryRepository inventoryRepository, CatalogCacheService catalogCacheService, RuntimeConfigService runtimeConfigService) {
        this(inventoryRepository, catalogCacheService, runtimeConfigService, null, null, null);
    }

    public AiAgentService(InventoryRepository inventoryRepository, RestClient restClient, String forecastingServiceUrl, String catalogServiceUrl) {
        this(inventoryRepository, null, restClient, forecastingServiceUrl, catalogServiceUrl);
    }

    public AiAgentService(
            InventoryRepository inventoryRepository,
            com.smartinventory.inventory.repository.StockPositionRepository stockPositionRepository,
            RestClient restClient,
            String forecastingServiceUrl,
            String catalogServiceUrl) {
        this.inventoryRepository = inventoryRepository;
        this.stockPositionRepository = stockPositionRepository;
        this.catalogCacheService = new CatalogCacheService();
        this.runtimeConfigService = new RuntimeConfigService();
        this.restClient = restClient;
        this.forecastingServiceUrl = forecastingServiceUrl;
        this.catalogServiceUrl = catalogServiceUrl;
        this.forecastingCircuitBreaker = DownstreamResilienceConfig.createDefaultCircuitBreakerRegistry()
                .circuitBreaker(DownstreamResilienceConfig.FORECASTING_CB);
        this.forecastingBulkhead = DownstreamResilienceConfig.createDefaultBulkheadRegistry()
                .bulkhead(DownstreamResilienceConfig.FORECASTING_BULKHEAD);
    }

    public AiQueryResponse processQuery(AiQueryRequest request) {
        log.debug("Processing AI query: '{}'", PiiLogSanitizer.mask(request.getQuery()));
        RuntimeConfigDto config = runtimeConfigService.getConfig();
        log.trace("Active runtime configuration: maxContextLimit={}", config.getMaxContextLimit());

        // Defense against prompt injection: ignore client-supplied context and instructions
        request.setSystemInstruction(null);

        // 1. Always build inventory context server-side using smart targeted retrieval & DB pushdown projections
        List<InventoryItem> items = List.of();
        String queryText = request.getQuery() != null ? request.getQuery().toLowerCase() : "";

        // Check for targeted SKU pattern
        Matcher skuMatcher = Pattern.compile("(?i)\\b([A-Z0-9]+-[A-Z0-9-]+|SKU[0-9_]+)\\b").matcher(request.getQuery() != null ? request.getQuery() : "");
        InventorySummaryProjection summaryProjection = null;

        boolean matchedSku = false;
        if (skuMatcher.find()) {
            String targetSku = skuMatcher.group(1);
            if (!targetSku.equalsIgnoreCase("low-stock") && !targetSku.equalsIgnoreCase("out-of-stock") && !targetSku.equalsIgnoreCase("over-stock")) {
                matchedSku = true;
                Optional<InventoryItem> singleItem = inventoryRepository.findBySku(targetSku);
                items = singleItem.map(List::of).orElseGet(() -> {
                    List<InventoryItem> res = inventoryRepository.findTop250By();
                    return (res != null && !res.isEmpty()) ? res : inventoryRepository.findAll();
                });
            }
        }

        if (!matchedSku) {
            if (queryText.contains("summary") || queryText.contains("portfolio") || queryText.contains("valuation") || queryText.contains("overview") || queryText.contains("total")) {
                summaryProjection = inventoryRepository.getPortfolioSummaryProjection();
                if (summaryProjection != null) {
                    log.debug("Pushdown projection retrieved: totalSkus={}, totalQty={}", summaryProjection.getTotalSkus(), summaryProjection.getTotalQuantity());
                }
                List<InventoryItem> res = inventoryRepository.findTop250By();
                items = (res != null && !res.isEmpty()) ? res : inventoryRepository.findAll();
            } else if (queryText.contains("low stock") || queryText.contains("low-stock") || queryText.contains("low in stock") || queryText.contains("reorder") || queryText.contains("shortage") || queryText.contains("out of stock") || queryText.contains("out-of-stock") || queryText.contains("depleted")) {
                items = inventoryRepository.findLowStockItems();
                if (items == null || items.isEmpty()) {
                    List<InventoryItem> res = inventoryRepository.findTop250By();
                    items = (res != null && !res.isEmpty()) ? res : inventoryRepository.findAll();
                }
            } else {
                List<InventoryItem> res = inventoryRepository.findTop250By();
                items = (res != null && !res.isEmpty()) ? res : inventoryRepository.findAll();
            }
        }

        List<Map<String, Object>> contextList = new ArrayList<>();
        if (summaryProjection != null) {
            Map<String, Object> summaryMap = new HashMap<>();
            summaryMap.put("type", "PORTFOLIO_SUMMARY");
            summaryMap.put("totalSkus", summaryProjection.getTotalSkus());
            summaryMap.put("totalQuantity", summaryProjection.getTotalQuantity());
            summaryMap.put("lowStockCount", summaryProjection.getLowStockCount());
            summaryMap.put("outOfStockCount", summaryProjection.getOutOfStockCount());
            summaryMap.put("overstockedCount", summaryProjection.getOverstockedCount());
            contextList.add(summaryMap);
        }
        for (InventoryItem item : items) {
            Map<String, Object> map = new HashMap<>();
            map.put("sku", item.getSku());
            int effectiveQuantity = item.getQuantity() != null ? item.getQuantity() : 0;
            if (stockPositionRepository != null) {
                List<com.smartinventory.inventory.model.StockPosition> positions = stockPositionRepository.findBySku(item.getSku());
                if (positions != null && !positions.isEmpty()) {
                    effectiveQuantity = positions.stream()
                            .mapToInt(p -> p.getOnHandQuantity() != null ? p.getOnHandQuantity() : 0)
                            .sum();
                    List<Map<String, Object>> locBreakdown = positions.stream()
                            .map(p -> {
                                Map<String, Object> lm = new HashMap<>();
                                lm.put("locationId", p.getLocationId());
                                lm.put("lotId", p.getLotId());
                                lm.put("onHandQuantity", p.getOnHandQuantity());
                                lm.put("reservedQuantity", p.getReservedQuantity());
                                lm.put("availableToPromise", p.getAvailableToPromise());
                                return lm;
                            })
                            .toList();
                    map.put("locations", locBreakdown);
                }
            }
            map.put("quantity", effectiveQuantity);
            map.put("reorderThreshold", item.getReorderThreshold());
            map.put("warehouseLocation", item.getWarehouseLocation());
            contextList.add(map);
        }
        request.setInventoryContext(contextList);
        log.debug("Hydrated server-managed inventory context with {} items", contextList.size());

        // 2. Always build catalog context server-side from CatalogCacheService
        List<Map<String, Object>> catalogList = catalogCacheService.getCatalogList(restClient, catalogServiceUrl, catalogGrpcStub);
        request.setCatalogContext(catalogList != null ? catalogList : List.of());
        log.debug("Hydrated server-managed catalog context with {} products", request.getCatalogContext().size());

        // 3. Delegate to Forecasting AI Agent service under Resilience4j CircuitBreaker + Bulkhead
        Supplier<AiQueryResponse> downstreamCall = Bulkhead.decorateSupplier(
                forecastingBulkhead,
                CircuitBreaker.decorateSupplier(forecastingCircuitBreaker, () -> {
                    log.debug("Delegating query to forecasting AI service at {}", forecastingServiceUrl);
                    String apiKey = (forecastingApiKey != null && !forecastingApiKey.isBlank())
                            ? forecastingApiKey
                            : System.getenv("FORECASTING_API_KEY");
                    var requestSpec = restClient.post()
                            .uri(forecastingServiceUrl + "/api/ai/agent/chat")
                            .contentType(MediaType.APPLICATION_JSON);
                    if (apiKey != null && !apiKey.isBlank()) {
                        requestSpec.header("X-API-KEY", apiKey);
                    }
                    String correlationId = MDC.get("correlationId");
                    if (correlationId != null && !correlationId.isBlank()) {
                        requestSpec.header("X-Correlation-ID", correlationId);
                    }
                    String traceId = MDC.get("traceId");
                    String spanId = MDC.get("spanId");
                    if (traceId != null && traceId.length() == 32 && spanId != null && spanId.length() == 16) {
                        requestSpec.header("traceparent", "00-" + traceId + "-" + spanId + "-01");
                    }
                    return requestSpec
                            .body(request)
                            .retrieve()
                            .body(AiQueryResponse.class);
                })
        );

        try {
            AiQueryResponse response = downstreamCall.get();
            log.debug("Successfully received response from forecasting service with risk level: {}", response != null ? response.getRiskLevel() : "N/A");
            return response;
        } catch (Exception e) {
            log.warn("Call to forecasting service failed or circuit open (state={}) at {}: {}. Generating local fallback response.",
                    forecastingCircuitBreaker.getState(), forecastingServiceUrl, e.getMessage());
            return generateFallbackResponse(request);
        }
    }

    private AiQueryResponse generateFallbackResponse(AiQueryRequest request) {
        log.info("Generating local fallback response for query: '{}'", PiiLogSanitizer.mask(request.getQuery()));
        List<Map<String, Object>> invContext = request.getInventoryContext() != null ? request.getInventoryContext() : List.of();
        List<Map<String, Object>> catContext = request.getCatalogContext() != null ? request.getCatalogContext() : List.of();

        Map<String, Map<String, Object>> catalogBySku = new HashMap<>();
        for (Map<String, Object> prod : catContext) {
            if (prod.get("sku") != null) {
                catalogBySku.put(String.valueOf(prod.get("sku")).toUpperCase(), prod);
            }
        }

        int totalSkus = invContext.size();
        int totalQuantity = 0;
        double totalValuation = 0.0;

        List<String> lowStockSkus = new ArrayList<>();
        List<String> outOfStockSkus = new ArrayList<>();
        List<String> overstockedSkus = new ArrayList<>();

        Map<String, Integer> warehouseQty = new HashMap<>();
        Map<String, Integer> categoryQty = new HashMap<>();

        for (Map<String, Object> item : invContext) {
            String sku = String.valueOf(item.get("sku"));
            int qty = item.get("quantity") instanceof Number ? ((Number) item.get("quantity")).intValue() : 0;
            int threshold = item.get("reorderThreshold") instanceof Number ? ((Number) item.get("reorderThreshold")).intValue() : 10;
            String warehouse = item.get("warehouseLocation") != null ? String.valueOf(item.get("warehouseLocation")) : "Unassigned";

            Map<String, Object> prod = catalogBySku.get(sku.toUpperCase());
            if (prod == null) {
                prod = catalogCacheService.getCatalogProductBySku(sku);
            }
            double price = 0.0;
            String category = "General";

            if (prod != null) {
                if (prod.get("price") instanceof Number) {
                    price = ((Number) prod.get("price")).doubleValue();
                }
                if (prod.get("category") != null) {
                    category = String.valueOf(prod.get("category"));
                }
            }

            totalQuantity += qty;
            totalValuation += (qty * price);

            warehouseQty.put(warehouse, warehouseQty.getOrDefault(warehouse, 0) + qty);
            categoryQty.put(category, categoryQty.getOrDefault(category, 0) + qty);

            if (qty == 0) {
                outOfStockSkus.add(sku);
            } else if (qty <= threshold) {
                lowStockSkus.add(sku);
            } else if (qty > 500) {
                overstockedSkus.add(sku);
            }
        }

        String lowerQuery = request.getQuery() != null ? request.getQuery().toLowerCase() : "";

        // Custom Top-N / Sorted / Superlative Fallback Handler
        if ((lowerQuery.contains("top") || lowerQuery.contains("sort") || lowerQuery.contains("lowest") ||
            lowerQuery.contains("highest") || lowerQuery.contains("order by") || lowerQuery.contains("most expensive") ||
            lowerQuery.contains("cheapest") || lowerQuery.contains("highest value") || lowerQuery.contains("lowest value")) &&
            !lowerQuery.contains("low in stock") && !lowerQuery.contains("low stock") && !lowerQuery.contains("reorder")) {

            int limit = 10;
            Matcher limitMatcher = Pattern.compile("(?:top|lowest|highest|first|limit)\\s+(\\d+)").matcher(lowerQuery);
            if (limitMatcher.find()) {
                try {
                    limit = Integer.parseInt(limitMatcher.group(1));
                } catch (NumberFormatException ignored) {}
            } else if (lowerQuery.contains("which item") || lowerQuery.contains("what item")) {
                limit = 5;
            }

            boolean ascending = lowerQuery.contains("lowest") || lowerQuery.contains("lowes") || lowerQuery.contains("ascending") || lowerQuery.contains(" asc") || lowerQuery.contains("cheapest");
            List<Map<String, Object>> sortedList = new ArrayList<>(invContext);

            if (lowerQuery.contains("per value") || lowerQuery.contains("per unit") || lowerQuery.contains("unit price") || lowerQuery.contains("price per") || lowerQuery.contains("per item") || lowerQuery.contains("price") || lowerQuery.contains("cost") || lowerQuery.contains("expensive") || lowerQuery.contains("cheapest")) {
                sortedList.sort((a, b) -> {
                    String skuA = String.valueOf(a.get("sku")).toUpperCase();
                    String skuB = String.valueOf(b.get("sku")).toUpperCase();
                    Map<String, Object> pAObj = catalogBySku.getOrDefault(skuA, catalogCacheService.getCatalogProductBySku(skuA));
                    Map<String, Object> pBObj = catalogBySku.getOrDefault(skuB, catalogCacheService.getCatalogProductBySku(skuB));
                    double pA = pAObj != null && pAObj.get("price") instanceof Number ? ((Number) pAObj.get("price")).doubleValue() : 0.0;
                    double pB = pBObj != null && pBObj.get("price") instanceof Number ? ((Number) pBObj.get("price")).doubleValue() : 0.0;
                    return ascending ? Double.compare(pA, pB) : Double.compare(pB, pA);
                });
            } else if (lowerQuery.contains("value") || lowerQuery.contains("valuation") || lowerQuery.contains("worth")) {
                sortedList.sort((a, b) -> {
                    String skuA = String.valueOf(a.get("sku")).toUpperCase();
                    String skuB = String.valueOf(b.get("sku")).toUpperCase();
                    int qA = a.get("quantity") instanceof Number ? ((Number) a.get("quantity")).intValue() : 0;
                    int qB = b.get("quantity") instanceof Number ? ((Number) b.get("quantity")).intValue() : 0;
                    Map<String, Object> pAObj = catalogBySku.getOrDefault(skuA, catalogCacheService.getCatalogProductBySku(skuA));
                    Map<String, Object> pBObj = catalogBySku.getOrDefault(skuB, catalogCacheService.getCatalogProductBySku(skuB));
                    double pA = pAObj != null && pAObj.get("price") instanceof Number ? ((Number) pAObj.get("price")).doubleValue() : 0.0;
                    double pB = pBObj != null && pBObj.get("price") instanceof Number ? ((Number) pBObj.get("price")).doubleValue() : 0.0;
                    double vA = qA * pA;
                    double vB = qB * pB;
                    return ascending ? Double.compare(vA, vB) : Double.compare(vB, vA);
                });
            } else {
                // Default sort by quantity
                sortedList.sort((a, b) -> {
                    int qA = a.get("quantity") instanceof Number ? ((Number) a.get("quantity")).intValue() : 0;
                    int qB = b.get("quantity") instanceof Number ? ((Number) b.get("quantity")).intValue() : 0;
                    return ascending ? Integer.compare(qA, qB) : Integer.compare(qB, qA);
                });
            }

            if (sortedList.size() > limit) {
                sortedList = sortedList.subList(0, limit);
            }

            StringBuilder sb = new StringBuilder();
            String metricName = (lowerQuery.contains("value") || lowerQuery.contains("valuation")) ? "Valuation" :
                    ((lowerQuery.contains("price") || lowerQuery.contains("expensive") || lowerQuery.contains("cheapest")) ? "Price" : "Quantity");
            sb.append(String.format("### Top %d Inventory Items (Sorted by %s)%n%n",
                    sortedList.size(),
                    metricName + (ascending ? " Ascending" : " Descending")));
            sb.append("| SKU | Category | Warehouse | Quantity | Unit Price | Total Valuation |\n");
            sb.append("|---|---|---|---|---|---|\n");
            for (Map<String, Object> item : sortedList) {
                String sku = String.valueOf(item.get("sku"));
                int qty = item.get("quantity") instanceof Number ? ((Number) item.get("quantity")).intValue() : 0;
                String warehouse = item.get("warehouseLocation") != null ? String.valueOf(item.get("warehouseLocation")) : "Unassigned";
                Map<String, Object> prod = catalogBySku.get(sku.toUpperCase());
                if (prod == null) {
                    prod = catalogCacheService.getCatalogProductBySku(sku);
                }
                String category = prod != null && prod.get("category") != null ? String.valueOf(prod.get("category")) : "General";
                double price = prod != null && prod.get("price") instanceof Number ? ((Number) prod.get("price")).doubleValue() : 0.0;
                double val = qty * price;
                sb.append(String.format("| %s | %s | %s | %d | $%.2f | $%.2f |%n", sku, category, warehouse, qty, price, val));
            }
            return new AiQueryResponse(sb.toString(), List.of("Sorted inventory dataset generated."), "LOW");
        }

        if (lowerQuery.contains("tabular") || lowerQuery.contains("table") || lowerQuery.contains("detail")) {
            StringBuilder sb = new StringBuilder();
            sb.append("### Detailed Inventory Table\n\n");
            sb.append("| SKU | Category | Warehouse | Quantity | Reorder Threshold |\n");
            sb.append("|---|---|---|---|---|\n");
            for (Map<String, Object> item : invContext) {
                String sku = String.valueOf(item.get("sku"));
                int qty = item.get("quantity") instanceof Number ? ((Number) item.get("quantity")).intValue() : 0;
                int threshold = item.get("reorderThreshold") instanceof Number ? ((Number) item.get("reorderThreshold")).intValue() : 10;
                String warehouse = item.get("warehouseLocation") != null ? String.valueOf(item.get("warehouseLocation")) : "Unassigned";
                Map<String, Object> prod = catalogBySku.get(sku.toUpperCase());
                if (prod == null) {
                    prod = catalogCacheService.getCatalogProductBySku(sku);
                }
                String category = prod != null && prod.get("category") != null ? String.valueOf(prod.get("category")) : "General";
                sb.append(String.format("| %s | %s | %s | %d | %d |\n", sku, category, warehouse, qty, threshold));
            }
            return new AiQueryResponse(sb.toString(), List.of("Review detailed stock distribution across warehouses."), "LOW");
        }

        if (lowerQuery.contains("how many") || lowerQuery.contains("distinct") || lowerQuery.contains("skus")) {
            String answer = String.format("The inventory currently tracks **%d distinct SKUs** across all active warehouses.", totalSkus);
            return new AiQueryResponse(answer, List.of("Maintain optimal SKU catalog tracking."), "LOW");
        }

        StringBuilder sb = new StringBuilder();
        sb.append("### Inventory Fallback Summary\n\n");
        sb.append(String.format("- **Total SKUs Tracked**: %d\n", totalSkus));
        sb.append(String.format("- **Total Stock Quantity**: %d units\n", totalQuantity));
        sb.append(String.format("- **Estimated Portfolio Valuation**: $%,.2f\n\n", totalValuation));

        if (!outOfStockSkus.isEmpty()) {
            sb.append(String.format("⚠️ **Out of Stock SKUs (%d)**: %s\n", outOfStockSkus.size(), String.join(", ", outOfStockSkus)));
        }
        if (!lowStockSkus.isEmpty()) {
            sb.append(String.format("🔔 **Low Stock SKUs (%d)**: %s\n", lowStockSkus.size(), String.join(", ", lowStockSkus)));
        }
        if (!overstockedSkus.isEmpty()) {
            sb.append(String.format("📦 **Overstocked SKUs (%d)**: %s\n", overstockedSkus.size(), String.join(", ", overstockedSkus)));
        }

        List<String> recommendations = new ArrayList<>();
        if (!outOfStockSkus.isEmpty()) {
            recommendations.add("Urgent: Restock out-of-stock items immediately to prevent lost sales.");
        }
        if (!lowStockSkus.isEmpty()) {
            recommendations.add("Warning: Place purchase orders for low-stock items approaching reorder thresholds.");
        }
        if (recommendations.isEmpty()) {
            recommendations.add("Inventory levels are healthy across all tracked warehouses.");
        }

        String riskLevel = "LOW";
        if (!outOfStockSkus.isEmpty()) {
            riskLevel = "CRITICAL";
        } else if (!lowStockSkus.isEmpty()) {
            riskLevel = "HIGH";
        }

        return new AiQueryResponse(sb.toString(), recommendations, riskLevel, true, java.time.Instant.now().toString());
    }
}
