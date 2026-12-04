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

import com.smartinventory.inventory.config.CapabilityReadinessHealthIndicator;
import com.smartinventory.inventory.config.DownstreamResilienceConfig;
import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import com.smartinventory.inventory.dto.AiQueryRequest;
import com.smartinventory.inventory.dto.AiQueryResponse;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.repository.InventoryRepository;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.actuate.health.Status;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.client.ExpectedCount.manyTimes;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class DownstreamResilienceTest {

    @Test
    void forecastingDown_shouldFallbackGracefullyAndExportCircuitBreakerMetrics() {
        InventoryRepository repo = mock(InventoryRepository.class);
        when(repo.findLowStockItems()).thenReturn(List.of(new InventoryItem("SKU-R4J", 2, 10, "WH-1")));

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(manyTimes(), requestTo("http://forecasting-down:8083/api/ai/agent/chat"))
                .andExpect(header("X-Correlation-ID", org.hamcrest.Matchers.notNullValue()))
                .andRespond(withServerError());

        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        CircuitBreakerRegistry cbRegistry = DownstreamResilienceConfig.createDefaultCircuitBreakerRegistry();
        BulkheadRegistry bhRegistry = DownstreamResilienceConfig.createDefaultBulkheadRegistry();
        DownstreamResilienceConfig resilienceConfig = new DownstreamResilienceConfig();
        resilienceConfig.catalogCircuitBreaker(cbRegistry, meterRegistry);
        CircuitBreaker forecastingCb = resilienceConfig.forecastingCircuitBreaker(cbRegistry);
        resilienceConfig.forecastingBulkhead(bhRegistry);

        CatalogCacheService cacheService = new CatalogCacheService(meterRegistry, cbRegistry,
                DownstreamResilienceConfig.createDefaultRetryRegistry(), bhRegistry);
        AiAgentService agentService = new AiAgentService(
                repo,
                cacheService,
                new RuntimeConfigService(),
                builder,
                cbRegistry,
                bhRegistry);
        org.springframework.test.util.ReflectionTestUtils.setField(agentService, "forecastingServiceUrl", "http://forecasting-down:8083");
        org.springframework.test.util.ReflectionTestUtils.setField(agentService, "catalogServiceUrl", "http://catalog-down:8082");

        org.slf4j.MDC.put("correlationId", "corr-test-resilience");
        try {
            for (int i = 0; i < 6; i++) {
                AiQueryResponse response = agentService.processQuery(new AiQueryRequest("Which items are low in stock?"));
                assertNotNull(response);
                assertTrue(response.getAnswer().contains("SKU-R4J"));
            }
        } finally {
            org.slf4j.MDC.clear();
        }

        assertEquals(CircuitBreaker.State.OPEN, forecastingCb.getState());
        assertNotNull(meterRegistry.find("resilience4j.circuitbreaker.state")
                .tag("name", DownstreamResilienceConfig.FORECASTING_CB)
                .gauge());
    }

    @Test
    void catalogServiceFailure_shouldServeStaleCacheAndOpenCircuitBreaker() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        CircuitBreakerRegistry cbRegistry = DownstreamResilienceConfig.createDefaultCircuitBreakerRegistry();
        RetryRegistry retryRegistry = DownstreamResilienceConfig.createDefaultRetryRegistry();
        BulkheadRegistry bhRegistry = DownstreamResilienceConfig.createDefaultBulkheadRegistry();

        CatalogCacheService cache = new CatalogCacheService(meterRegistry, cbRegistry, retryRegistry, bhRegistry);
        cache.updateCache(List.of(Map.of("sku", "SKU-CACHED", "name", "Cached Product", "price", 99.0)));

        // Force TTL expiry so getCatalogList attempts upstream refresh
        org.springframework.test.util.ReflectionTestUtils.setField(cache, "ttl", java.time.Duration.ZERO);

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(manyTimes(), requestTo("http://catalog-down:8082/api/catalog"))
                .andRespond(withServerError());

        List<Map<String, Object>> result = cache.getCatalogList(builder.build(), "http://catalog-down:8082");
        assertEquals(1, result.size());
        assertEquals("SKU-CACHED", result.get(0).get("sku"));
        assertTrue(meterRegistry.counter("catalog.cache.refresh", "result", "stale_served").count() >= 1.0);
    }

    @Test
    void catalogServiceSuccess_shouldPropagateCorrelationIdHeader() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("http://catalog-ok:8082/api/catalog"))
                .andExpect(header("X-Correlation-ID", "corr-catalog-42"))
                .andRespond(withSuccess("[{\"sku\":\"SKU-1\",\"name\":\"Item\",\"price\":12.5}]", MediaType.APPLICATION_JSON));

        CatalogCacheService cache = new CatalogCacheService();
        org.slf4j.MDC.put("correlationId", "corr-catalog-42");
        try {
            List<Map<String, Object>> items = cache.getCatalogList(builder.build(), "http://catalog-ok:8082");
            assertEquals(1, items.size());
            assertEquals("SKU-1", items.get(0).get("sku"));
        } finally {
            org.slf4j.MDC.clear();
        }
        server.verify();
    }

    @Test
    void capabilityReadinessHealthIndicator_shouldFailWhenStrictSkipLockedUnsupported() {
        DbCapabilityProbe probe = mock(DbCapabilityProbe.class);
        when(probe.probeCapabilities()).thenReturn(new DbCapabilities(
                "MySQL", DatabaseType.MYSQL, 5, 7, false,
                DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "unsupported"));

        ReservationProperties props = new ReservationProperties();
        props.setStrategy("UNIT_POOL_SKIP_LOCKED");

        CapabilityReadinessHealthIndicator indicator = new CapabilityReadinessHealthIndicator(probe, props);
        assertEquals(Status.DOWN, indicator.health().getStatus());

        props.setStrategy("AUTO");
        assertEquals(Status.DOWN, indicator.health().getStatus());
    }
}
