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

import org.springframework.beans.factory.InitializingBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * T4.1 / R4-1: Fail-fast guard for the {@code prod} profile. Refuses startup when insecure
 * defaults (public seed passwords, blank/short JWT secret, default/short webhook HMAC secret,
 * missing service URLs, or wildcard/localhost CORS) are present.
 */
@Component
public class ProdSecurityValidator implements InitializingBean {

    public static final String DEV_WEBHOOK_SECRET = "dev-webhook-hmac-secret-change-in-prod";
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
    private final String webhookSecret;
    private final boolean webhookEnabled;

    public ProdSecurityValidator(
            Environment environment,
            String jwtSecret,
            String appCorsOrigins,
            String managementCorsOrigins) {
        this(
                environment,
                jwtSecret,
                appCorsOrigins,
                managementCorsOrigins,
                resolveWebhookSecretFromEnv(environment),
                environment == null || environment.getProperty("inventory.webhook.enabled", Boolean.class, true)
        );
    }

    @Autowired
    public ProdSecurityValidator(
            Environment environment,
            @Value("${app.jwt.secret:}") String jwtSecret,
            @Value("${ALLOWED_ORIGINS:${app.cors.allowed-origins:${inventory.cors.allowed-origins:}}}") String appCorsOrigins,
            @Value("${management.endpoints.web.cors.allowed-origins:}") String managementCorsOrigins,
            @Value("${inventory.webhook.secret:${WEBHOOK_HMAC_SECRET:" + DEV_WEBHOOK_SECRET + "}}") String webhookSecret,
            @Value("${inventory.webhook.enabled:true}") boolean webhookEnabled) {
        this.environment = environment;
        this.jwtSecret = jwtSecret;
        this.appCorsOrigins = appCorsOrigins;
        this.managementCorsOrigins = managementCorsOrigins;
        this.webhookSecret = webhookSecret;
        this.webhookEnabled = webhookEnabled;
    }

    private static String resolveWebhookSecretFromEnv(Environment environment) {
        if (environment == null) {
            return DEV_WEBHOOK_SECRET;
        }
        String prop = environment.getProperty("inventory.webhook.secret");
        if (prop != null) {
            return prop;
        }
        String envVar = environment.getProperty("WEBHOOK_HMAC_SECRET");
        return envVar != null ? envVar : DEV_WEBHOOK_SECRET;
    }

    @Override
    public void afterPropertiesSet() {
        validate();
    }

    public void validate() {
        if (environment == null || !environment.acceptsProfiles(Profiles.of("prod"))) {
            return;
        }

        List<String> errors = new ArrayList<>();

        for (Map.Entry<String, String> entry : PUBLIC_DEFAULT_PASSWORDS.entrySet()) {
            String property = entry.getKey();
            String forbiddenDefault = entry.getValue();
            String configured = environment.getProperty(property, forbiddenDefault);
            if (forbiddenDefault.equals(configured)) {
                errors.add(property + " must not use the public default password.");
            }
        }

        if (jwtSecret == null || jwtSecret.isBlank()
                || jwtSecret.getBytes(StandardCharsets.UTF_8).length < 32) {
            errors.add("APP_JWT_SECRET (app.jwt.secret) must be non-blank and at least 32 bytes.");
        }

        if (webhookEnabled && (webhookSecret == null || webhookSecret.isBlank()
                || DEV_WEBHOOK_SECRET.equals(webhookSecret)
                || webhookSecret.getBytes(StandardCharsets.UTF_8).length < 32)) {
            errors.add("inventory.webhook.secret (WEBHOOK_HMAC_SECRET) must be non-blank, must not use the dev default, and must be at least 32 bytes.");
        }

        if (appCorsOrigins == null || appCorsOrigins.isBlank() || containsWildcardOrigin(appCorsOrigins) || containsWildcardOrigin(System.getenv("ALLOWED_ORIGINS"))) {
            errors.add("CORS allowed-origins must be non-empty and must not be '*'.");
        }

        if (containsWildcardOrigin(managementCorsOrigins)) {
            errors.add("management.endpoints.web.cors.allowed-origins must not be '*'.");
        }

        String catalogUrl = environment.getProperty("catalog.service.url");
        if (catalogUrl == null || catalogUrl.isBlank() || catalogUrl.contains("localhost") || catalogUrl.contains("127.0.0.1")) {
            errors.add("CATALOG_SERVICE_URL (catalog.service.url) is required in prod and must not be localhost.");
        }

        String forecastingUrl = environment.getProperty("forecasting.service.url");
        if (forecastingUrl == null || forecastingUrl.isBlank() || forecastingUrl.contains("localhost") || forecastingUrl.contains("127.0.0.1")) {
            errors.add("FORECASTING_SERVICE_URL (forecasting.service.url) is required in prod and must not be localhost.");
        }

        validateRedisSecurity(errors);
        validateKafkaSecurity(errors);
        validateInternalGrpcToken(errors);

        if (!errors.isEmpty()) {
            throw new IllegalStateException("Refusing to start in 'prod' profile:\n- " + String.join("\n- ", errors));
        }
    }

    private void validateInternalGrpcToken(List<String> errors) {
        String token = environment.getProperty("grpc.internal.auth-token");
        if (token == null) {
            token = environment.getProperty("GRPC_INTERNAL_AUTH_TOKEN");
        }
        if (token == null || token.isBlank() || "internal-secret-token".equals(token.trim())) {
            errors.add("grpc.internal.auth-token (GRPC_INTERNAL_AUTH_TOKEN) must be set and must not use the default 'internal-secret-token' in prod.");
        }
    }

    private void validateRedisSecurity(List<String> errors) {
        String redisUrl = environment.getProperty("spring.data.redis.url");
        String redisHost = environment.getProperty("spring.data.redis.host");
        boolean redisConfigured = (redisUrl != null && !redisUrl.isBlank())
                || (redisHost != null && !redisHost.isBlank());
        if (!redisConfigured) {
            return;
        }
        String redisPassword = environment.getProperty("spring.data.redis.password");
        boolean hasUrlAuth = redisUrl != null && redisUrl.contains("@") && redisUrl.indexOf('@') > redisUrl.indexOf("://") + 3;
        if ((redisPassword == null || redisPassword.isBlank()) && !hasUrlAuth) {
            errors.add("spring.data.redis.password must be set when Redis is configured in prod.");
        }
        boolean sslEnabled = environment.getProperty("spring.data.redis.ssl.enabled", Boolean.class, false);
        boolean hasRediss = redisUrl != null && redisUrl.startsWith("rediss://");
        if (!sslEnabled && !hasRediss) {
            errors.add("spring.data.redis.ssl.enabled must be true (or use rediss:// in spring.data.redis.url) in prod.");
        }
    }

    private void validateKafkaSecurity(List<String> errors) {
        String bootstrapServers = environment.getProperty("spring.kafka.bootstrap-servers");
        if (bootstrapServers == null || bootstrapServers.isBlank()) {
            return;
        }
        String protocol = environment.getProperty("spring.kafka.security.protocol");
        if (protocol == null || protocol.isBlank()) {
            protocol = environment.getProperty("spring.kafka.properties.security.protocol");
        }
        boolean secureProtocol = "SSL".equalsIgnoreCase(protocol) || "SASL_SSL".equalsIgnoreCase(protocol);
        if (!secureProtocol) {
            errors.add("spring.kafka.security.protocol (or spring.kafka.properties.security.protocol) must be SSL or SASL_SSL when Kafka is configured in prod.");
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
