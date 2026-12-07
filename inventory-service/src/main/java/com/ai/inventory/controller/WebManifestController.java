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

import com.ai.inventory.config.BrandingProperties;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@RestController
@Tag(name = "Web Manifest", description = "Dynamic web app manifest endpoint")
public class WebManifestController {

    private final BrandingProperties brandingProperties;

    public WebManifestController(BrandingProperties brandingProperties) {
        this.brandingProperties = brandingProperties;
    }

    @GetMapping(value = "/manifest.webmanifest", produces = "application/manifest+json")
    @Operation(summary = "Get dynamic PWA web app manifest")
    public ResponseEntity<Map<String, Object>> getWebManifest() {
        String name = brandingProperties.getProductName();
        String shortName = brandingProperties.getShortName();

        Map<String, Object> manifest = Map.of(
                "name", name,
                "short_name", shortName,
                "icons", List.of(
                        Map.of(
                                "src", "/assets/logo/android-chrome-192x192.png",
                                "sizes", "192x192",
                                "type", "image/png"
                        ),
                        Map.of(
                                "src", "/assets/logo/android-chrome-512x512.png",
                                "sizes", "512x512",
                                "type", "image/png"
                        )
                ),
                "theme_color", "#0B0F19",
                "background_color", "#0B0F19",
                "display", "standalone"
        );

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("application/manifest+json"))
                .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                .body(manifest);
    }
}
