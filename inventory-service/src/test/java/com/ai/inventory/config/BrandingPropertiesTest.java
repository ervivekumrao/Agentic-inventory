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

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class BrandingPropertiesTest {

    private Validator validator;
    private BrandingProperties properties;

    @BeforeEach
    void setUp() {
        ValidatorFactory factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
        properties = new BrandingProperties();
    }

    @Test
    void defaultValues_areValid() {
        assertThat(properties.getProductName()).isEqualTo("Agentic Inventory");
        assertThat(properties.getShortName()).isEqualTo("Agentic Inventory");
        assertThat(properties.getTagline()).isEmpty();
        assertThat(properties.getOrganization()).isEmpty();
        assertThat(properties.getSupportUrl()).isEmpty();
        assertThat(properties.getEmailDomain()).isEqualTo("example.com");
        assertThat(properties.getLogoDir()).isEmpty();
        assertThat(properties.getSeed().getEmailDomain()).isEmpty();
        assertThat(properties.getUsers().getAllowedEmailDomains()).isEmpty();

        Set<ConstraintViolation<BrandingProperties>> violations = validator.validate(properties);
        assertThat(violations).isEmpty();
    }

    @Test
    void shortName_defaultsToProductName_whenBlank() {
        properties.setProductName("Custom Name");
        properties.setShortName("");
        assertThat(properties.getShortName()).isEqualTo("Custom Name");

        properties.setShortName("Custom Short");
        assertThat(properties.getShortName()).isEqualTo("Custom Short");
    }

    @Test
    void productName_validation_rejectsBlankOrTooLong() {
        properties.setProductName("");
        Set<ConstraintViolation<BrandingProperties>> violations = validator.validate(properties);
        assertThat(violations).isNotEmpty();

        properties.setProductName("A".repeat(61));
        violations = validator.validate(properties);
        assertThat(violations).isNotEmpty();
    }

    @Test
    void productName_validation_rejectsAngleBracketsAndControlChars() {
        properties.setProductName("<script>alert(1)</script>");
        assertThat(properties.isProductNameSanitized()).isFalse();

        properties.setProductName("Agentic\nInventory");
        assertThat(properties.isProductNameSanitized()).isFalse();

        properties.setProductName("Valid Product Name");
        assertThat(properties.isProductNameSanitized()).isTrue();
    }

    @Test
    void supportUrl_validation_acceptsHttpAndHttpsOnly() {
        properties.setSupportUrl("https://support.example.com");
        assertThat(properties.isSupportUrlValid()).isTrue();

        properties.setSupportUrl("http://support.example.com");
        assertThat(properties.isSupportUrlValid()).isTrue();

        properties.setSupportUrl("javascript:alert(1)");
        assertThat(properties.isSupportUrlValid()).isFalse();

        properties.setSupportUrl("ftp://files.example.com");
        assertThat(properties.isSupportUrlValid()).isFalse();
    }

    @Test
    void emailDomain_validation_rejectsAtSignAndInvalidFormats() {
        properties.setEmailDomain("example.com");
        assertThat(properties.isEmailDomainValid()).isTrue();

        properties.setEmailDomain("foo@bar.com");
        assertThat(properties.isEmailDomainValid()).isFalse();

        properties.setEmailDomain("invalid_domain");
        assertThat(properties.isEmailDomainValid()).isFalse();
    }

    @Test
    void seedEmailDomain_validation() {
        properties.getSeed().setEmailDomain("example.com");
        assertThat(properties.getSeed().isSeedEmailDomainValid()).isTrue();

        properties.getSeed().setEmailDomain("foo@bar.com");
        assertThat(properties.getSeed().isSeedEmailDomainValid()).isFalse();
    }

    @Test
    void setters_handleNullGracefully() {
        properties.setProductName(null);
        assertThat(properties.getProductName()).isEmpty();

        properties.setShortName(null);
        assertThat(properties.getShortName()).isEmpty();

        properties.setTagline(null);
        assertThat(properties.getTagline()).isEmpty();

        properties.setOrganization(null);
        assertThat(properties.getOrganization()).isEmpty();

        properties.setSupportUrl(null);
        assertThat(properties.getSupportUrl()).isEmpty();

        properties.setEmailDomain(null);
        assertThat(properties.getEmailDomain()).isEqualTo("example.com");

        properties.setLogoDir(null);
        assertThat(properties.getLogoDir()).isEmpty();

        properties.setSeed(null);
        assertThat(properties.getSeed()).isNotNull();

        properties.setUsers(null);
        assertThat(properties.getUsers()).isNotNull();

        properties.getUsers().setAllowedEmailDomains(List.of("example.com"));
        assertThat(properties.getUsers().getAllowedEmailDomains()).containsExactly("example.com");
    }
}
