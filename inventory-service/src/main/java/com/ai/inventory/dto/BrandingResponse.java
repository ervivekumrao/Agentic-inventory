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

package com.ai.inventory.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Public application branding information")
public class BrandingResponse {

    @Schema(description = "Configured full product name", example = "Agentic Inventory")
    private String productName;

    @Schema(description = "Configured short product name for compact spaces", example = "Agentic Inv")
    private String shortName;

    @Schema(description = "Configured marketing tagline", example = "Enterprise Autonomous Supply Chain Platform")
    private String tagline;

    @Schema(description = "Configured organization name", example = "Acme Corp")
    private String organization;

    @Schema(description = "Configured support URL", example = "https://support.example.com")
    private String supportUrl;

    @Schema(description = "Configured primary email domain for placeholders and examples", example = "example.com")
    private String emailDomain;

    @Schema(description = "Whether a custom logo directory is active", example = "false")
    private boolean customLogo;

    public BrandingResponse() {
    }

    public BrandingResponse(String productName, String shortName, String tagline, String organization,
                            String supportUrl, String emailDomain, boolean customLogo) {
        this.productName = productName;
        this.shortName = shortName;
        this.tagline = tagline;
        this.organization = organization;
        this.supportUrl = supportUrl;
        this.emailDomain = emailDomain;
        this.customLogo = customLogo;
    }

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName;
    }

    public String getShortName() {
        return shortName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName;
    }

    public String getTagline() {
        return tagline;
    }

    public void setTagline(String tagline) {
        this.tagline = tagline;
    }

    public String getOrganization() {
        return organization;
    }

    public void setOrganization(String organization) {
        this.organization = organization;
    }

    public String getSupportUrl() {
        return supportUrl;
    }

    public void setSupportUrl(String supportUrl) {
        this.supportUrl = supportUrl;
    }

    public String getEmailDomain() {
        return emailDomain;
    }

    public void setEmailDomain(String emailDomain) {
        this.emailDomain = emailDomain;
    }

    public boolean isCustomLogo() {
        return customLogo;
    }

    public void setCustomLogo(boolean customLogo) {
        this.customLogo = customLogo;
    }
}
