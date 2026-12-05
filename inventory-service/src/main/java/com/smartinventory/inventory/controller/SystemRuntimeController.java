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

package com.smartinventory.inventory.controller;

import com.smartinventory.inventory.config.DownstreamResilienceConfig;
import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.actuate.health.HealthContributor;
import org.springframework.boot.actuate.health.HealthContributorRegistry;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.boot.actuate.health.Status;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/v1/admin/system", "/api/admin/system"})
@Tag(name = "System Runtime", description = "Admin-only JVM, OS, database, and dependency runtime diagnostics")
public class SystemRuntimeController {

    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;
    private final Environment environment;
    private final ObjectProvider<HealthContributorRegistry> healthContributorRegistryProvider;
    private final ObjectProvider<CircuitBreakerRegistry> circuitBreakerRegistryProvider;
    private final ObjectProvider<KafkaListenerEndpointRegistry> kafkaRegistryProvider;

    @Autowired
    public SystemRuntimeController(
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties,
            Environment environment,
            ObjectProvider<HealthContributorRegistry> healthContributorRegistryProvider,
            ObjectProvider<CircuitBreakerRegistry> circuitBreakerRegistryProvider,
            ObjectProvider<KafkaListenerEndpointRegistry> kafkaRegistryProvider
    ) {
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
        this.environment = environment;
        this.healthContributorRegistryProvider = healthContributorRegistryProvider;
        this.circuitBreakerRegistryProvider = circuitBreakerRegistryProvider;
        this.kafkaRegistryProvider = kafkaRegistryProvider;
    }

    @GetMapping("/runtime")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get admin-only JVM, OS, database, and dependency runtime diagnostics")
    public ResponseEntity<SystemRuntimeResponse> getRuntimeInfo() {
        String[] activeProfilesArr = environment != null ? environment.getActiveProfiles() : new String[0];
        List<String> activeProfiles = activeProfilesArr.length > 0 ? List.of(activeProfilesArr) : List.of("default");

        DbCapabilities caps = capabilityProbe != null ? capabilityProbe.probeCapabilities() : null;
        String dbProduct = caps != null ? caps.product() : "Unknown";
        String dbVersion = caps != null ? (caps.majorVersion() + "." + caps.minorVersion()) : "0.0";
        String dbTier = caps != null ? caps.maturity().name() : "UNSUPPORTED";
        String dbDialect = caps != null ? caps.dialectType().name() : "UNKNOWN";
        String skipLockedSyntax = caps != null ? caps.skipLockedSyntax().name() : "NONE";
        String strategy = resolveStrategySafely(caps);

        Map<String, String> dependencies = new LinkedHashMap<>();
        dependencies.put("kafka", resolveKafkaStatus());
        dependencies.put("catalog", resolveCircuitBreakerOrHealth("catalog", DownstreamResilienceConfig.CATALOG_CB));
        dependencies.put("forecasting", resolveCircuitBreakerOrHealth("forecasting", DownstreamResilienceConfig.FORECASTING_CB));

        return ResponseEntity.ok(new SystemRuntimeResponse(
                System.getProperty("java.version", "unknown"),
                System.getProperty("java.vendor", "unknown"),
                SpringBootVersion.getVersion(),
                System.getProperty("os.name", "unknown"),
                System.getProperty("os.arch", "unknown"),
                Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().maxMemory() / (1024L * 1024L),
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000L,
                activeProfiles,
                dbProduct,
                dbVersion,
                dbTier,
                dbDialect,
                skipLockedSyntax,
                strategy,
                dependencies
        ));
    }

    private String resolveKafkaStatus() {
        String fromHealth = readHealthIndicatorStatus("kafka");
        if (fromHealth != null) {
            return fromHealth;
        }
        KafkaListenerEndpointRegistry kafkaRegistry = kafkaRegistryProvider != null
                ? kafkaRegistryProvider.getIfAvailable()
                : null;
        if (kafkaRegistry != null) {
            return kafkaRegistry.isRunning() ? "UP" : "DOWN";
        }
        return "UNKNOWN";
    }

    private String resolveCircuitBreakerOrHealth(String healthName, String cbName) {
        String fromHealth = readHealthIndicatorStatus(healthName);
        if (fromHealth != null) {
            return fromHealth;
        }
        CircuitBreakerRegistry cbRegistry = circuitBreakerRegistryProvider != null
                ? circuitBreakerRegistryProvider.getIfAvailable()
                : null;
        if (cbRegistry != null) {
            CircuitBreaker cb = cbRegistry.circuitBreaker(cbName);
            if (cb.getState() == CircuitBreaker.State.OPEN || cb.getState() == CircuitBreaker.State.FORCED_OPEN) {
                return "DOWN";
            }
            return "UP";
        }
        return "UNKNOWN";
    }

    private String readHealthIndicatorStatus(String name) {
        HealthContributorRegistry registry = healthContributorRegistryProvider != null
                ? healthContributorRegistryProvider.getIfAvailable()
                : null;
        if (registry == null) {
            return null;
        }
        HealthContributor contributor = registry.getContributor(name);
        if (contributor instanceof HealthIndicator indicator) {
            Status status = indicator.health().getStatus();
            return Status.UP.equals(status) ? "UP" : "DOWN";
        }
        return null;
    }

    private String resolveStrategySafely(DbCapabilities caps) {
        if (reservationProperties == null || caps == null) {
            return "UNSUPPORTED";
        }
        try {
            return reservationProperties.resolveEffectiveStrategy(caps);
        } catch (RuntimeException ex) {
            return "UNSUPPORTED";
        }
    }

    public record SystemRuntimeResponse(
            String javaVersion,
            String javaVendor,
            String springBootVersion,
            String osName,
            String osArch,
            int availableProcessors,
            long maxMemoryMb,
            long uptimeSeconds,
            List<String> activeProfiles,
            String databaseProduct,
            String databaseVersion,
            String databaseTier,
            String databaseDialect,
            String skipLockedSyntax,
            String reservationStrategy,
            Map<String, String> dependencies
    ) {
    }
}
