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

package com.ai.catalog.config;

import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Fail-fast guard for the {@code prod} profile in catalog-service. Refuses startup when
 * MongoDB is configured without authentication or TLS.
 */
@Component
public class ProdMongoSecurityValidator implements InitializingBean {

    private final Environment environment;

    public ProdMongoSecurityValidator(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        if (environment == null || !environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }

        String uri = environment.getProperty("spring.data.mongodb.uri");
        String host = environment.getProperty("spring.data.mongodb.host");
        boolean uriConfigured = uri != null && !uri.isBlank();
        boolean hostConfigured = host != null && !host.isBlank();
        List<String> errors = new ArrayList<>();

        String grpcToken = environment.getProperty("grpc.internal.auth-token");
        if (grpcToken == null) {
            grpcToken = environment.getProperty("GRPC_INTERNAL_AUTH_TOKEN");
        }
        if (grpcToken == null || grpcToken.isBlank() || "internal-secret-token".equals(grpcToken.trim())) {
            errors.add("grpc.internal.auth-token (GRPC_INTERNAL_AUTH_TOKEN) must be set and must not use the default 'internal-secret-token' in prod.");
        }

        if (uriConfigured || hostConfigured) {
            String username = environment.getProperty("spring.data.mongodb.username");
            String password = environment.getProperty("spring.data.mongodb.password");
            boolean hasSeparateAuth = username != null && !username.isBlank() && password != null && !password.isBlank();

            if (uriConfigured) {
                String trimmed = uri.trim();
                int schemeEnd = trimmed.indexOf("://");
                boolean hasUriAuth = schemeEnd >= 0 && trimmed.indexOf('@') > schemeEnd + 3;
                if (!hasUriAuth && !hasSeparateAuth) {
                    errors.add("spring.data.mongodb.uri must include credentials (or set spring.data.mongodb.username and password) in prod.");
                }
                String lower = trimmed.toLowerCase(Locale.ROOT);
                boolean hasTls = lower.startsWith("mongodb+srv://")
                        || lower.contains("tls=true")
                        || lower.contains("ssl=true");
                if (!hasTls) {
                    errors.add("spring.data.mongodb.uri must enable TLS (mongodb+srv://, tls=true, or ssl=true) in prod.");
                }
            } else {
                if (!hasSeparateAuth) {
                    errors.add("spring.data.mongodb.username and spring.data.mongodb.password must be set when MongoDB is configured in prod.");
                }
                boolean sslEnabled = environment.getProperty("spring.data.mongodb.ssl.enabled", Boolean.class, false);
                if (!sslEnabled) {
                    errors.add("spring.data.mongodb.ssl.enabled must be true when MongoDB is configured in prod.");
                }
            }
        }

        if (!errors.isEmpty()) {
            throw new IllegalStateException("Refusing to start catalog-service in 'prod' profile:\n- " + String.join("\n- ", errors));
        }
    }
}
