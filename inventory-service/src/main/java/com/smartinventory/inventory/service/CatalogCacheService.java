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

import com.smartinventory.catalog.grpc.v1.CatalogServiceGrpc.CatalogServiceBlockingStub;
import com.smartinventory.inventory.config.DownstreamResilienceConfig;
import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.StampedLock;
import java.util.function.Supplier;

@Service
public class CatalogCacheService {

    private static final Logger log = LoggerFactory.getLogger(CatalogCacheService.class);

    public record CatalogSnapshot(
            List<Map<String, Object>> items,
            Map<String, Map<String, Object>> bySku,
            long fetchedAtMs
    ) {}

    private final StampedLock lock = new StampedLock();
    private CatalogSnapshot currentSnapshot = new CatalogSnapshot(List.of(), Map.of(), 0L);

    @Value("${inventory.cache.catalog.ttl:300s}")
    private Duration ttl = Duration.ofMinutes(5);

    @Value("${inventory.cache.catalog.jitter-ratio:0.2}")
    private double jitterRatio = 0.2;

    @Value("${inventory.cache.catalog.max-stale:3600s}")
    private Duration maxStale = Duration.ofHours(1);

    @Value("${inventory.cache.catalog.failure-backoff:15s}")
    private Duration failureBackoff = Duration.ofSeconds(15);

    private final MeterRegistry meterRegistry;
    private final CircuitBreaker catalogCircuitBreaker;
    private final Retry catalogGetRetry;
    private final Bulkhead catalogBulkhead;
    private final AtomicBoolean isRefreshing = new AtomicBoolean(false);
    private volatile long nextAttemptAllowedAtMs = 0L;

    @Autowired
    public CatalogCacheService(
            @Autowired(required = false) MeterRegistry meterRegistry,
            @Autowired(required = false) CircuitBreakerRegistry circuitBreakerRegistry,
            @Autowired(required = false) RetryRegistry retryRegistry,
            @Autowired(required = false) BulkheadRegistry bulkheadRegistry) {
        this.meterRegistry = meterRegistry;
        this.catalogCircuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker(DownstreamResilienceConfig.CATALOG_CB)
                : DownstreamResilienceConfig.createDefaultCircuitBreakerRegistry().circuitBreaker(DownstreamResilienceConfig.CATALOG_CB);
        this.catalogGetRetry = retryRegistry != null
                ? retryRegistry.retry(DownstreamResilienceConfig.CATALOG_RETRY)
                : DownstreamResilienceConfig.createDefaultRetryRegistry().retry(DownstreamResilienceConfig.CATALOG_RETRY);
        this.catalogBulkhead = bulkheadRegistry != null
                ? bulkheadRegistry.bulkhead(DownstreamResilienceConfig.CATALOG_BULKHEAD)
                : DownstreamResilienceConfig.createDefaultBulkheadRegistry().bulkhead(DownstreamResilienceConfig.CATALOG_BULKHEAD);
    }

    public CatalogCacheService(MeterRegistry meterRegistry) {
        this(meterRegistry, null, null, null);
    }

    public CatalogCacheService() {
        this(null, null, null, null);
    }

    private void recordMetric(String resultTag) {
        if (meterRegistry != null) {
            try {
                meterRegistry.counter("catalog.cache.refresh", "result", resultTag).increment();
            } catch (Exception ignored) {}
        }
    }

    public List<Map<String, Object>> getCatalogList(RestClient restClient, String catalogServiceUrl) {
        return getCatalogList(restClient, catalogServiceUrl, null);
    }

    public List<Map<String, Object>> getCatalogList(
            RestClient restClient,
            String catalogServiceUrl,
            CatalogServiceBlockingStub catalogGrpcStub) {

        long now = System.currentTimeMillis();
        long effectiveTtlMs = (long) (ttl.toMillis() * (1.0 + ThreadLocalRandom.current().nextDouble(0, Math.max(0.01, jitterRatio))));

        boolean isValid = isCacheValid(effectiveTtlMs);
        if (isValid) {
            return getCachedListOptimistic();
        }

        if (now < nextAttemptAllowedAtMs) {
            if (isStaleAcceptable(now)) {
                recordMetric("stale_served");
                return getCachedListOptimistic();
            }
        }

        if (isRefreshing.compareAndSet(false, true)) {
            try {
                List<Map<String, Object>> fresh = fetchUpstream(restClient, catalogServiceUrl, catalogGrpcStub);
                if (fresh != null) {
                    updateCache(fresh);
                    nextAttemptAllowedAtMs = 0L;
                    recordMetric("ok");
                    return getCachedListOptimistic();
                } else {
                    long backoffJitter = (long) (failureBackoff.toMillis() * (1.0 + ThreadLocalRandom.current().nextDouble(0, Math.max(0.01, jitterRatio))));
                    nextAttemptAllowedAtMs = System.currentTimeMillis() + backoffJitter;
                    recordMetric("fail");
                }
            } finally {
                isRefreshing.set(false);
            }
        }

        if (isStaleAcceptable(now)) {
            recordMetric("stale_served");
            return getCachedListOptimistic();
        }

        return getCachedListOptimistic();
    }

    private List<Map<String, Object>> fetchUpstream(
            RestClient restClient,
            String catalogServiceUrl,
            CatalogServiceBlockingStub catalogGrpcStub) {

        Supplier<List<Map<String, Object>>> protectedCall = () -> {
            if (catalogGrpcStub != null) {
                try {
                    CatalogServiceBlockingStub stubWithDeadline = catalogGrpcStub.withDeadlineAfter(2000, java.util.concurrent.TimeUnit.MILLISECONDS);
                    com.smartinventory.catalog.grpc.v1.ListCatalogItemsResponse response = stubWithDeadline.listCatalogItems(
                            com.smartinventory.catalog.grpc.v1.ListCatalogItemsRequest.newBuilder().build());

                    if (response != null) {
                        List<Map<String, Object>> freshList = new ArrayList<>();
                        for (com.smartinventory.catalog.grpc.v1.CatalogItemMessage item : response.getItemsList()) {
                            Map<String, Object> map = new HashMap<>();
                            map.put("sku", item.getSku());
                            map.put("name", item.getName());
                            map.put("category", item.getCategory());
                            map.put("price", item.getPrice());
                            map.put("description", item.getDescription());
                            freshList.add(map);
                        }
                        return freshList;
                    }
                } catch (Exception e) {
                    log.warn("Catalog gRPC query failed: {}. Falling back to REST...", e.getMessage());
                }
            }

            if (restClient != null && catalogServiceUrl != null) {
                var spec = restClient.get().uri(catalogServiceUrl + "/api/catalog");
                String corrId = MDC.get("correlationId");
                if (corrId != null && !corrId.isBlank()) {
                    spec.header("X-Correlation-ID", corrId);
                }
                List<Map<String, Object>> freshList = spec
                        .retrieve()
                        .body(new ParameterizedTypeReference<>() {});
                if (freshList != null) {
                    return freshList;
                }
            }
            throw new IllegalStateException("Catalog upstream returned null or no client configured");
        };

        // Wrap idempotent GET upstream calls with Resilience4j Bulkhead + CircuitBreaker + Jittered Retry
        Supplier<List<Map<String, Object>>> resilient = Bulkhead.decorateSupplier(
                catalogBulkhead,
                CircuitBreaker.decorateSupplier(
                        catalogCircuitBreaker,
                        Retry.decorateSupplier(catalogGetRetry, protectedCall)
                )
        );

        try {
            return resilient.get();
        } catch (Exception e) {
            log.warn("Resilience4j catalog fetch failed/short-circuited (state={}): {}",
                    catalogCircuitBreaker.getState(), e.getMessage());
            return null;
        }
    }

    public boolean isCacheValid() {
        return isCacheValid(ttl.toMillis());
    }

    public boolean isCacheValid(long customTtlMs) {
        long stamp = lock.tryOptimisticRead();
        long fetchedAt = currentSnapshot.fetchedAtMs();
        boolean hasSnapshot = currentSnapshot.fetchedAtMs() > 0L;
        if (!lock.validate(stamp)) {
            stamp = lock.readLock();
            try {
                fetchedAt = currentSnapshot.fetchedAtMs();
                hasSnapshot = currentSnapshot.fetchedAtMs() > 0L;
            } finally {
                lock.unlockRead(stamp);
            }
        }
        return hasSnapshot && (System.currentTimeMillis() - fetchedAt < customTtlMs);
    }

    public boolean isStaleAcceptable(long nowMs) {
        long stamp = lock.tryOptimisticRead();
        long fetchedAt = currentSnapshot.fetchedAtMs();
        if (!lock.validate(stamp)) {
            stamp = lock.readLock();
            try {
                fetchedAt = currentSnapshot.fetchedAtMs();
            } finally {
                lock.unlockRead(stamp);
            }
        }
        return fetchedAt > 0L && (nowMs - fetchedAt < maxStale.toMillis());
    }

    public List<Map<String, Object>> getCachedListOptimistic() {
        long stamp = lock.tryOptimisticRead();
        CatalogSnapshot snap = this.currentSnapshot;
        if (!lock.validate(stamp)) {
            stamp = lock.readLock();
            try {
                snap = this.currentSnapshot;
            } finally {
                lock.unlockRead(stamp);
            }
        }
        return snap != null && snap.items() != null ? Collections.unmodifiableList(snap.items()) : List.of();
    }

    public Map<String, Object> getCatalogProductBySku(String sku) {
        if (sku == null) return null;
        long stamp = lock.tryOptimisticRead();
        Map<String, Map<String, Object>> bySkuMap = currentSnapshot.bySku();
        if (!lock.validate(stamp)) {
            stamp = lock.readLock();
            try {
                bySkuMap = currentSnapshot.bySku();
            } finally {
                lock.unlockRead(stamp);
            }
        }
        return bySkuMap != null ? bySkuMap.get(sku.toUpperCase()) : null;
    }

    public void updateCache(List<Map<String, Object>> freshList) {
        if (freshList == null) return;
        Map<String, Map<String, Object>> newMap = new HashMap<>();
        for (Map<String, Object> item : freshList) {
            Object skuObj = item.get("sku");
            if (skuObj != null) {
                newMap.put(String.valueOf(skuObj).toUpperCase(), item);
            }
        }

        CatalogSnapshot newSnapshot = new CatalogSnapshot(new ArrayList<>(freshList), Collections.unmodifiableMap(newMap), System.currentTimeMillis());
        long stamp = lock.writeLock();
        try {
            this.currentSnapshot = newSnapshot;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    public void clearCache() {
        long stamp = lock.writeLock();
        try {
            this.currentSnapshot = new CatalogSnapshot(List.of(), Map.of(), 0L);
            this.nextAttemptAllowedAtMs = 0L;
        } finally {
            lock.unlockWrite(stamp);
        }
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        long delayMs = ThreadLocalRandom.current().nextLong(0, 10000);
        log.info("Scheduling catalog cache warm-up with {}ms jitter delay...", delayMs);
    }
}
