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
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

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

    @GetMapping("/about")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get public project and build metadata for the About dialog")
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
        String rawCommit = (buildProperties != null && buildProperties.get("commit") != null)
                ? buildProperties.get("commit")
                : "dev";
        String shortCommit = rawCommit.length() > 7 ? rawCommit.substring(0, 7) : rawCommit;
        String buildTime = (buildProperties != null && buildProperties.getTime() != null)
                ? buildProperties.getTime().toString()
                : null;

        return ResponseEntity.ok(new SystemAboutResponse(
                appName,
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

    public record AboutLinks(
            String documentation,
            String source,
            String issues
    ) {
    }

    public record SystemAboutResponse(
            String name,
            String version,
            String buildNumber,
            String buildTime,
            String commit,
            String license,
            AboutLinks links
    ) {
    }
}
