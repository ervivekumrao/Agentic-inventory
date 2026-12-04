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

package com.smartinventory.inventory.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * T4.1: Fail-fast guard for the {@code prod} profile. Refuses startup when insecure
 * defaults (public seed passwords, blank/short JWT secret, or wildcard CORS) are present.
 */
@Component
public class ProdSecurityValidator implements InitializingBean {

    private static final Map<String, String> PUBLIC_DEFAULT_PASSWORDS = new LinkedHashMap<>();

    static {
        PUBLIC_DEFAULT_PASSWORDS.put("app.security.default-admin-password", "admin123");
        PUBLIC_DEFAULT_PASSWORDS.put("app.security.default-manager-password", "manager123");
        PUBLIC_DEFAULT_PASSWORDS.put("app.security.default-operator-password", "operator123");
        PUBLIC_DEFAULT_PASSWORDS.put("app.security.default-viewer-password", "viewer123");
    }

    private final Environment environment;
    private final String jwtSecret;
    private final String appCorsOrigins;
    private final String managementCorsOrigins;

    public ProdSecurityValidator(
            Environment environment,
            @Value("${app.jwt.secret:}") String jwtSecret,
            @Value("${ALLOWED_ORIGINS:${app.cors.allowed-origins:}}") String appCorsOrigins,
            @Value("${management.endpoints.web.cors.allowed-origins:}") String managementCorsOrigins) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.appCorsOrigins = appCorsOrigins;
        this.managementCorsOrigins = managementCorsOrigins;
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        if (environment == null || !environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }

        for (Map.Entry<String, String> entry : PUBLIC_DEFAULT_PASSWORDS.entrySet()) {
            String property = entry.getKey();
            String forbiddenDefault = entry.getValue();
            String configured = environment.getProperty(property, forbiddenDefault);
            if (forbiddenDefault.equals(configured)) {
                throw new IllegalStateException("Refusing to start in 'prod' profile: " + property
                        + " must not use the public default password.");
            }
        }

        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("Refusing to start in 'prod' profile: APP_JWT_SECRET (app.jwt.secret) "
                    + "must be non-blank and at least 32 bytes.");
        }

        if (containsWildcardOrigin(appCorsOrigins) || containsWildcardOrigin(System.getenv("ALLOWED_ORIGINS"))) {
            throw new IllegalStateException("Refusing to start in 'prod' profile: CORS allowed-origins must not be '*'.");
        }

        if (containsWildcardOrigin(managementCorsOrigins)) {
            throw new IllegalStateException("Refusing to start in 'prod' profile: management.endpoints.web.cors.allowed-origins must not be '*'.");
        }
    }

    private boolean containsWildcardOrigin(String rawOrigins) {
        if (rawOrigins == null || rawOrigins.isBlank()) {
            return false;
        }
        return Arrays.stream(rawOrigins.split(","))
                .map(String::trim)
                .anyMatch("*"::equals);
    }
}
