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

import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/admin/system", "/api/admin/system"})
@Tag(name = "System Capabilities", description = "Database capability probe and reservation strategy diagnostics")
public class SystemCapabilitiesController {

    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;

    public SystemCapabilitiesController(
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties
    ) {
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
    }

    @GetMapping("/capabilities")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Get probed database capabilities and effective reservation strategy")
    public ResponseEntity<SystemCapabilitiesResponse> getCapabilities() {
        DbCapabilities caps = capabilityProbe.probeCapabilities();
        String effectiveStrategy = resolveEffectiveStrategySafely(caps);
        String vendorFolder = resolveFlywayVendorFolder(caps);
        List<String> hotSkus = reservationProperties.getHotSkus() != null
                ? List.copyOf(reservationProperties.getHotSkus())
                : List.of();

        return ResponseEntity.ok(new SystemCapabilitiesResponse(
                caps.product(),
                caps.majorVersion() + "." + caps.minorVersion(),
                caps.majorVersion(),
                caps.minorVersion(),
                caps.probeResult(),
                caps.supportsSkipLocked(),
                caps.skipLockedSyntax().name(),
                caps.maturity().name(),
                effectiveStrategy,
                reservationProperties.getStrategy(),
                vendorFolder,
                hotSkus,
                buildExplanation(caps, effectiveStrategy)
        ));
    }

    private String resolveEffectiveStrategySafely(DbCapabilities caps) {
        try {
            return reservationProperties.resolveEffectiveStrategy(caps);
        } catch (RuntimeException ex) {
            return "UNSUPPORTED";
        }
    }

    private String resolveFlywayVendorFolder(DbCapabilities caps) {
        String productLower = caps.product() != null ? caps.product().toLowerCase() : "";
        if (productLower.contains("h2")) {
            return "h2 (postgresql)";
        }
        return switch (caps.dialectType()) {
            case POSTGRESQL -> "postgresql";
            case MYSQL -> "mysql";
            case MSSQL -> "sqlserver";
            case ORACLE -> "oracle";
            case DB2 -> "db2";
        };
    }

    private String buildExplanation(DbCapabilities caps, String effectiveStrategy) {
        if ("UNSUPPORTED".equals(effectiveStrategy)) {
            if (caps.failureReason() != null && !caps.failureReason().isBlank()) {
                return caps.failureReason();
            }
            if ("failed".equalsIgnoreCase(caps.probeResult())) {
                return "Executable skip-locked probe failed; upgrade to a supported DB version ("
                        + DbCapabilityProbe.SUPPORTED_ENGINES_SUMMARY + ").";
            }
            return "Database " + caps.product() + " " + caps.majorVersion() + "." + caps.minorVersion()
                    + " does not meet strict SKIP LOCKED requirements; upgrade to a supported DB version ("
                    + DbCapabilityProbe.SUPPORTED_ENGINES_SUMMARY + ").";
        }
        return "Using UNIT_POOL_SKIP_LOCKED (" + caps.skipLockedSyntax() + ", probe=" + caps.probeResult() + ").";
    }

    public record SystemCapabilitiesResponse(
            String product,
            String version,
            int majorVersion,
            int minorVersion,
            String probeResult,
            boolean supportsSkipLocked,
            String skipLockedSyntax,
            String tier,
            String effectiveStrategy,
            String configuredStrategy,
            String flywayVendorFolder,
            List<String> hotSkus,
            String explanation
    ) {
    }
}
