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

package com.smartinventory.inventory.config;

import io.github.resilience4j.bulkhead.Bulkhead;
import io.github.resilience4j.bulkhead.BulkheadConfig;
import io.github.resilience4j.bulkhead.BulkheadRegistry;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerConfig;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.core.IntervalFunction;
import io.github.resilience4j.micrometer.tagged.TaggedBulkheadMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedCircuitBreakerMetrics;
import io.github.resilience4j.micrometer.tagged.TaggedRetryMetrics;
import io.github.resilience4j.retry.Retry;
import io.github.resilience4j.retry.RetryConfig;
import io.github.resilience4j.retry.RetryRegistry;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Configures Resilience4j CircuitBreaker, Bulkhead, and idempotent-GET Retry primitives
 * for downstream calls to catalog-service and forecasting-service, exporting state metrics to Micrometer (T5.1).
 */
@Configuration
public class DownstreamResilienceConfig {

    public static final String CATALOG_CB = "catalogService";
    public static final String CATALOG_RETRY = "catalogServiceGet";
    public static final String CATALOG_BULKHEAD = "catalogService";
    public static final String FORECASTING_CB = "forecastingService";
    public static final String FORECASTING_BULKHEAD = "forecastingService";

    public static CircuitBreakerRegistry createDefaultCircuitBreakerRegistry() {
        CircuitBreakerConfig defaultConfig = CircuitBreakerConfig.custom()
                .failureRateThreshold(50.0f)
                .slidingWindowSize(10)
                .minimumNumberOfCalls(5)
                .waitDurationInOpenState(Duration.ofSeconds(15))
                .permittedNumberOfCallsInHalfOpenState(3)
                .automaticTransitionFromOpenToHalfOpenEnabled(true)
                .build();
        return CircuitBreakerRegistry.of(defaultConfig);
    }

    public static RetryRegistry createDefaultRetryRegistry() {
        RetryConfig getRetryConfig = RetryConfig.custom()
                .maxAttempts(3)
                .intervalFunction(IntervalFunction.ofExponentialRandomBackoff(Duration.ofMillis(100), 2.0, 0.5))
                .build();
        return RetryRegistry.of(getRetryConfig);
    }

    public static BulkheadRegistry createDefaultBulkheadRegistry() {
        BulkheadConfig bulkheadConfig = BulkheadConfig.custom()
                .maxConcurrentCalls(20)
                .maxWaitDuration(Duration.ofMillis(100))
                .build();
        return BulkheadRegistry.of(bulkheadConfig);
    }

    @Bean
    public CircuitBreaker catalogCircuitBreaker(
            CircuitBreakerRegistry registry,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        CircuitBreaker cb = registry.circuitBreaker(CATALOG_CB);
        if (meterRegistry != null) {
            TaggedCircuitBreakerMetrics.ofCircuitBreakerRegistry(registry).bindTo(meterRegistry);
        }
        return cb;
    }

    @Bean
    public CircuitBreaker forecastingCircuitBreaker(CircuitBreakerRegistry registry) {
        return registry.circuitBreaker(FORECASTING_CB);
    }

    @Bean
    public Retry catalogGetRetry(
            RetryRegistry registry,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        Retry retry = registry.retry(CATALOG_RETRY);
        if (meterRegistry != null) {
            TaggedRetryMetrics.ofRetryRegistry(registry).bindTo(meterRegistry);
        }
        return retry;
    }

    @Bean
    public Bulkhead catalogBulkhead(
            BulkheadRegistry registry,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        Bulkhead bh = registry.bulkhead(CATALOG_BULKHEAD);
        if (meterRegistry != null) {
            TaggedBulkheadMetrics.ofBulkheadRegistry(registry).bindTo(meterRegistry);
        }
        return bh;
    }

    @Bean
    public Bulkhead forecastingBulkhead(BulkheadRegistry registry) {
        return registry.bulkhead(FORECASTING_BULKHEAD);
    }
}
