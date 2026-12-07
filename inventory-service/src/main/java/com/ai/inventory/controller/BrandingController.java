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
import com.ai.inventory.dto.BrandingResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.util.concurrent.TimeUnit;

@RestController
@RequestMapping("/api/v1/public/branding")
@Tag(name = "Branding", description = "Public branding configuration endpoints")
public class BrandingController {

    private final BrandingProperties brandingProperties;

    public BrandingController(BrandingProperties brandingProperties) {
        this.brandingProperties = brandingProperties;
    }

    @GetMapping
    @Operation(summary = "Get public application branding configuration")
    public ResponseEntity<BrandingResponse> getPublicBranding() {
        boolean customLogo = isCustomLogoConfigured();
        BrandingResponse response = new BrandingResponse(
                brandingProperties.getProductName(),
                brandingProperties.getShortName(),
                brandingProperties.getTagline(),
                brandingProperties.getOrganization(),
                brandingProperties.getSupportUrl(),
                brandingProperties.getEmailDomain(),
                customLogo
        );

        return ResponseEntity.ok()
                .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                .body(response);
    }

    private boolean isCustomLogoConfigured() {
        String dir = brandingProperties.getLogoDir();
        if (dir == null || dir.isBlank()) {
            return false;
        }
        File logoDirectory = new File(dir);
        return logoDirectory.exists() && logoDirectory.isDirectory();
    }
}
