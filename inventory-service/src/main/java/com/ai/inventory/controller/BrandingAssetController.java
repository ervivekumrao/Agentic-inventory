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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

@RestController
@Tag(name = "Branding Assets", description = "Public custom logo and asset streaming endpoints")
public class BrandingAssetController {

    private static final Logger log = LoggerFactory.getLogger(BrandingAssetController.class);
    private static final long MAX_SVG_SIZE_BYTES = 256 * 1024; // 256 KB

    private static final Set<String> ALLOWED_FILENAMES = Set.of(
            "logo.svg",
            "logo-dark.svg",
            "logo-light.svg",
            "logo-symbol.svg",
            "favicon.svg",
            "logo.png",
            "logo-dark.png",
            "logo-light.png",
            "favicon.png"
    );

    private final BrandingProperties brandingProperties;

    public BrandingAssetController(BrandingProperties brandingProperties) {
        this.brandingProperties = brandingProperties;
    }

    @GetMapping("/branding/{filename:.+}")
    @Operation(summary = "Stream custom branding image asset or fallback")
    public ResponseEntity<Resource> getBrandingAsset(@PathVariable("filename") String filename) {
        if (filename == null || filename.isBlank()) {
            return ResponseEntity.notFound().build();
        }

        String sanitizedFilename = filename.trim().toLowerCase(Locale.ROOT);
        if (sanitizedFilename.contains("..") || sanitizedFilename.contains("/") || sanitizedFilename.contains("\\") || !ALLOWED_FILENAMES.contains(sanitizedFilename)) {
            return ResponseEntity.notFound().build();
        }

        String logoDir = brandingProperties.getLogoDir();
        if (logoDir != null && !logoDir.isBlank()) {
            File customFile = new File(logoDir, sanitizedFilename);
            if (customFile.exists() && customFile.isFile() && customFile.canRead()) {
                if (sanitizedFilename.endsWith(".svg")) {
                    if (isSafeSvgFile(customFile)) {
                        return serveCustomAsset(customFile, MediaType.valueOf("image/svg+xml"));
                    } else {
                        log.warn("Custom SVG branding asset '{}' failed security validation and was ignored.", customFile.getAbsolutePath());
                    }
                } else if (sanitizedFilename.endsWith(".png")) {
                    return serveCustomAsset(customFile, MediaType.IMAGE_PNG);
                }
            }
        }

        // Fallback 302 redirect to bundled asset
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create("/assets/logo/" + mapFallbackFilename(sanitizedFilename)))
                .build();
    }

    private boolean isSafeSvgFile(File file) {
        if (file.length() > MAX_SVG_SIZE_BYTES) {
            log.warn("SVG file '{}' exceeds 256 KB limit ({} bytes)", file.getName(), file.length());
            return false;
        }

        try {
            String content = Files.readString(file.toPath());
            String lowerContent = content.toLowerCase(Locale.ROOT);

            if (lowerContent.contains("<script") || lowerContent.contains("javascript:") || lowerContent.contains("onload=") || lowerContent.contains("onerror=")) {
                log.warn("SVG file '{}' contains active scripts or event handlers", file.getName());
                return false;
            }

            return lowerContent.contains("<svg");
        } catch (IOException e) {
            log.error("Failed to read SVG file for validation: {}", file.getName(), e);
            return false;
        }
    }

    private ResponseEntity<Resource> serveCustomAsset(File file, MediaType mediaType) {
        try {
            byte[] bytes = Files.readAllBytes(file.toPath());
            ByteArrayResource resource = new ByteArrayResource(bytes);

            return ResponseEntity.ok()
                    .contentType(mediaType)
                    .cacheControl(CacheControl.maxAge(300, TimeUnit.SECONDS).cachePublic())
                    .header("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox")
                    .header("X-Content-Type-Options", "nosniff")
                    .body(resource);
        } catch (IOException e) {
            log.error("Error reading custom branding asset file", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }

    private String mapFallbackFilename(String filename) {
        if ("logo.svg".equals(filename)) {
            return "logo-symbol.svg";
        }
        return filename;
    }
}
