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

package com.ai.inventory.config;

import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.annotation.Validated;

import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Configuration
@ConfigurationProperties("app.branding")
@Validated
public class BrandingProperties {

    @NotBlank(message = "app.branding.product-name is required")
    @Size(min = 1, max = 60, message = "app.branding.product-name must be between 1 and 60 characters")
    private String productName = "Agentic Inventory";

    @Size(max = 30, message = "app.branding.short-name cannot exceed 30 characters")
    private String shortName;

    @Size(max = 120, message = "app.branding.tagline cannot exceed 120 characters")
    private String tagline = "";

    @Size(max = 80, message = "app.branding.organization cannot exceed 80 characters")
    private String organization = "";

    private String supportUrl = "";

    private String emailDomain = "example.com";

    private String logoDir = "";

    @Valid
    private SeedProperties seed = new SeedProperties();

    @Valid
    private UsersProperties users = new UsersProperties();

    public String getProductName() {
        return productName;
    }

    public void setProductName(String productName) {
        this.productName = productName != null ? productName.trim() : "";
    }

    public String getShortName() {
        if (shortName != null && !shortName.isBlank()) {
            return shortName.trim();
        }
        return productName;
    }

    public void setShortName(String shortName) {
        this.shortName = shortName != null ? shortName.trim() : null;
    }

    public String getTagline() {
        return tagline != null ? tagline.trim() : "";
    }

    public void setTagline(String tagline) {
        this.tagline = tagline != null ? tagline.trim() : "";
    }

    public String getOrganization() {
        return organization != null ? organization.trim() : "";
    }

    public void setOrganization(String organization) {
        this.organization = organization != null ? organization.trim() : "";
    }

    public String getSupportUrl() {
        return supportUrl != null ? supportUrl.trim() : "";
    }

    public void setSupportUrl(String supportUrl) {
        this.supportUrl = supportUrl != null ? supportUrl.trim() : "";
    }

    public String getEmailDomain() {
        return emailDomain != null ? emailDomain.trim().toLowerCase(Locale.ROOT) : "example.com";
    }

    public void setEmailDomain(String emailDomain) {
        this.emailDomain = emailDomain != null ? emailDomain.trim().toLowerCase(Locale.ROOT) : "example.com";
    }

    public String getLogoDir() {
        return logoDir != null ? logoDir.trim() : "";
    }

    public void setLogoDir(String logoDir) {
        this.logoDir = logoDir != null ? logoDir.trim() : "";
    }

    public SeedProperties getSeed() {
        return seed;
    }

    public void setSeed(SeedProperties seed) {
        this.seed = seed != null ? seed : new SeedProperties();
    }

    public UsersProperties getUsers() {
        return users;
    }

    public void setUsers(UsersProperties users) {
        this.users = users != null ? users : new UsersProperties();
    }

    @AssertTrue(message = "app.branding.product-name cannot contain '<', '>', or control characters")
    public boolean isProductNameSanitized() {
        if (productName == null || productName.isBlank()) {
            return true;
        }
        if (productName.contains("<") || productName.contains(">")) {
            return false;
        }
        for (char c : productName.toCharArray()) {
            if (Character.isISOControl(c)) {
                return false;
            }
        }
        return true;
    }

    @AssertTrue(message = "app.branding.support-url must be a valid HTTP or HTTPS URL")
    public boolean isSupportUrlValid() {
        if (supportUrl == null || supportUrl.isBlank()) {
            return true;
        }
        try {
            URI uri = URI.create(supportUrl.trim());
            String scheme = uri.getScheme();
            if (scheme == null) {
                return false;
            }
            String lowerScheme = scheme.toLowerCase(Locale.ROOT);
            return ("http".equals(lowerScheme) || "https".equals(lowerScheme)) && uri.getHost() != null;
        } catch (Exception e) {
            return false;
        }
    }

    @AssertTrue(message = "app.branding.email-domain must not contain '@' and must be a valid host format")
    public boolean isEmailDomainValid() {
        if (emailDomain == null || emailDomain.isBlank()) {
            return false;
        }
        String domain = emailDomain.trim();
        if (domain.contains("@")) {
            return false;
        }
        return domain.matches("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$");
    }

    public static class SeedProperties {
        private String emailDomain = "";

        public String getEmailDomain() {
            return emailDomain != null ? emailDomain.trim().toLowerCase(Locale.ROOT) : "";
        }

        public void setEmailDomain(String emailDomain) {
            this.emailDomain = emailDomain != null ? emailDomain.trim().toLowerCase(Locale.ROOT) : "";
        }

        @AssertTrue(message = "app.branding.seed.email-domain must not contain '@'")
        public boolean isSeedEmailDomainValid() {
            if (emailDomain == null || emailDomain.isBlank()) {
                return true;
            }
            String domain = emailDomain.trim();
            if (domain.contains("@")) {
                return false;
            }
            return domain.matches("^[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}$");
        }
    }

    public static class UsersProperties {
        private List<String> allowedEmailDomains = new ArrayList<>();

        public List<String> getAllowedEmailDomains() {
            return allowedEmailDomains;
        }

        public void setAllowedEmailDomains(List<String> allowedEmailDomains) {
            this.allowedEmailDomains = allowedEmailDomains != null ? allowedEmailDomains : new ArrayList<>();
        }
    }
}
