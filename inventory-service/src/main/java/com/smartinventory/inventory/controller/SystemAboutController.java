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

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping({"/api/v1/system", "/api/system"})
@Tag(name = "System Information", description = "Authenticated project and build metadata for the About dialog")
public class SystemAboutController {

    private static final String REPO_URL = "https://github.com/ervivekumrao/Agentic-inventory";

    private final ObjectProvider<BuildProperties> buildPropertiesProvider;

    @Autowired
    public SystemAboutController(ObjectProvider<BuildProperties> buildPropertiesProvider) {
        this.buildPropertiesProvider = buildPropertiesProvider;
    }

    @Value("${app.product-name:${APP_PRODUCT_NAME:Agentic Inventory}}")
    private String configuredProductName = "Agentic Inventory";

    @Value("${app.email-domain:${APP_EMAIL_DOMAIN:agenticinventory.com}}")
    private String configuredEmailDomain = "agenticinventory.com";

    @GetMapping("/about")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get public project and build metadata for the About dialog")
    public ResponseEntity<SystemAboutResponse> getAboutInfo() {
        BuildProperties buildProperties = buildPropertiesProvider != null
                ? buildPropertiesProvider.getIfAvailable()
                : null;

        String appName = (buildProperties != null && buildProperties.getName() != null)
                ? buildProperties.getName()
                : configuredProductName;
        String appVersion = (buildProperties != null && buildProperties.getVersion() != null)
                ? buildProperties.getVersion()
                : "0.0.1-alpha";
        String buildNumber = (buildProperties != null && buildProperties.get("buildNumber") != null)
                ? buildProperties.get("buildNumber")
                : "local";
        String rawCommit = (buildProperties != null && buildProperties.get("commit") != null)
                ? buildProperties.get("commit")
                : "dev";
        String shortCommit = rawCommit.length() > 7 ? rawCommit.substring(0, 7) : rawCommit;
        String buildTime = (buildProperties != null && buildProperties.getTime() != null)
                ? buildProperties.getTime().toString()
                : null;

        return ResponseEntity.ok(new SystemAboutResponse(
                appName,
                configuredEmailDomain,
                appVersion,
                buildNumber,
                buildTime,
                shortCommit,
                "Apache-2.0",
                new AboutLinks(
                        REPO_URL + "#readme",
                        REPO_URL,
                        REPO_URL + "/issues"
                )
        ));
    }

    @Value("${catalog.service.url:http://localhost:8082}")
    private String catalogServiceUrl;

    @Value("${forecasting.service.url:http://localhost:8083}")
    private String forecastingServiceUrl;

    @Value("${grafana.url:http://localhost:3000}")
    private String grafanaUrl;

    @Value("${prometheus.url:http://localhost:9090}")
    private String prometheusUrl;

    private String formatPublicUrl(String rawUrl, String defaultPort, String defaultPath) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return "http://localhost:" + defaultPort + defaultPath;
        }
        String trimmed = rawUrl.trim();
        trimmed = trimmed
                .replace("http://catalog-service:", "http://localhost:")
                .replace("http://forecasting-service:", "http://localhost:")
                .replace("http://inventory-service:", "http://localhost:")
                .replace("http://grafana:", "http://localhost:")
                .replace("http://prometheus:", "http://localhost:");

        if (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        if (trimmed.endsWith("/swagger-ui.html") || trimmed.endsWith("/swagger-ui/index.html") || trimmed.endsWith("/docs")) {
            return trimmed;
        }
        return trimmed + defaultPath;
    }

    @GetMapping("/tools")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get configured system tools and external service URLs")
    public ResponseEntity<List<SystemTool>> getSystemTools(org.springframework.security.core.Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.ok(List.of());
        }
        boolean isPrivileged = authentication.getAuthorities().stream().anyMatch(a -> {
            String role = a.getAuthority().toUpperCase();
            return role.equals("ROLE_ADMIN") || role.equals("ADMIN");
        });
        if (!isPrivileged) {
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(List.of(
                new SystemTool("catalog-service", "Catalog Service API (Swagger UI)", formatPublicUrl(catalogServiceUrl, "8082", "/swagger-ui/index.html"), true),
                new SystemTool("forecasting-service", "Forecasting Service (FastAPI Docs)", formatPublicUrl(forecastingServiceUrl, "8083", "/docs"), true),
                new SystemTool("grafana", "Grafana Telemetry Dashboards", formatPublicUrl(grafanaUrl, "3000", ""), true),
                new SystemTool("prometheus", "Prometheus Time-Series Engine", formatPublicUrl(prometheusUrl, "9090", ""), true)
        ));
    }

    public record SystemTool(
            String id,
            String label,
            String url,
            boolean embed
    ) {
    }

    public record AboutLinks(
            String documentation,
            String source,
            String issues
    ) {
    }

    public record SystemAboutResponse(
            String name,
            String emailDomain,
            String version,
            String buildNumber,
            String buildTime,
            String commit,
            String license,
            AboutLinks links
    ) {
    }
}
