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
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.lang.management.ManagementFactory;
import java.util.List;

@RestController
@RequestMapping({"/api/v1/system", "/api/system"})
@Tag(name = "System Information", description = "Authenticated project, build, JVM, and database runtime information")
public class SystemAboutController {

    private final ObjectProvider<BuildProperties> buildPropertiesProvider;
    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;
    private final Environment environment;

    @Autowired
    public SystemAboutController(
            ObjectProvider<BuildProperties> buildPropertiesProvider,
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties,
            Environment environment
    ) {
        this.buildPropertiesProvider = buildPropertiesProvider;
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
        this.environment = environment;
    }

    @GetMapping("/about")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get project, build, JVM, and runtime information for the About dialog")
    public ResponseEntity<SystemAboutResponse> getAboutInfo() {
        BuildProperties buildProperties = buildPropertiesProvider != null
                ? buildPropertiesProvider.getIfAvailable()
                : null;

        String appName = (buildProperties != null && buildProperties.getName() != null)
                ? buildProperties.getName()
                : "Smart Inventory";
        String appVersion = (buildProperties != null && buildProperties.getVersion() != null)
                ? buildProperties.getVersion()
                : "0.0.1-alpha";
        String buildNumber = (buildProperties != null && buildProperties.get("buildNumber") != null)
                ? buildProperties.get("buildNumber")
                : "local";
        String commit = (buildProperties != null && buildProperties.get("commit") != null)
                ? buildProperties.get("commit")
                : "dev";
        String buildTime = (buildProperties != null && buildProperties.getTime() != null)
                ? buildProperties.getTime().toString()
                : null;

        String[] activeProfilesArr = environment != null ? environment.getActiveProfiles() : new String[0];
        List<String> activeProfiles = activeProfilesArr.length > 0 ? List.of(activeProfilesArr) : List.of("default");

        DbCapabilities caps = capabilityProbe != null ? capabilityProbe.probeCapabilities() : null;
        String dbProduct = caps != null ? caps.product() : "Unknown";
        String dbVersion = caps != null ? (caps.majorVersion() + "." + caps.minorVersion()) : "0.0";
        String dbDialect = caps != null ? caps.dialectType().name() : "UNKNOWN";
        String dbTier = caps != null ? caps.maturity().name() : "UNSUPPORTED";
        String skipLockedSyntax = caps != null ? caps.skipLockedSyntax().name() : "NONE";
        String strategy = resolveStrategySafely(caps);

        return ResponseEntity.ok(new SystemAboutResponse(
                appName,
                appVersion,
                buildNumber,
                commit,
                buildTime,
                "Apache-2.0",
                System.getProperty("java.version", "unknown"),
                System.getProperty("java.vm.name", "unknown"),
                System.getProperty("java.vendor", "unknown"),
                SpringBootVersion.getVersion(),
                System.getProperty("os.name", "unknown"),
                System.getProperty("os.version", "unknown"),
                System.getProperty("os.arch", "unknown"),
                Runtime.getRuntime().availableProcessors(),
                Runtime.getRuntime().maxMemory() / (1024L * 1024L),
                ManagementFactory.getRuntimeMXBean().getUptime() / 1000L,
                activeProfiles,
                dbProduct,
                dbVersion,
                dbDialect,
                dbTier,
                skipLockedSyntax,
                strategy
        ));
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

    public record SystemAboutResponse(
            String name,
            String version,
            String buildNumber,
            String commit,
            String buildTime,
            String license,
            String javaVersion,
            String jvmName,
            String jvmVendor,
            String springBootVersion,
            String osName,
            String osVersion,
            String osArch,
            int availableProcessors,
            long maxMemoryMb,
            long uptimeSeconds,
            List<String> activeProfiles,
            String databaseProduct,
            String databaseVersion,
            String databaseDialect,
            String databaseTier,
            String skipLockedSyntax,
            String reservationStrategy
    ) {
    }
}
