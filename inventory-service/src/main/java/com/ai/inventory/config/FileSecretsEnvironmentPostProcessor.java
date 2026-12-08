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

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Spring Boot EnvironmentPostProcessor supporting *_FILE environment variables
 * for mounting secrets as files in Docker/Kubernetes production environments.
 * When X_FILE is set and points to a readable file, its trimmed contents override property X.
 */
public class FileSecretsEnvironmentPostProcessor implements EnvironmentPostProcessor, Ordered {

    public static final String PROPERTY_SOURCE_NAME = "fileSecretsPropertySource";

    private static final List<SecretMapping> SECRET_MAPPINGS = List.of(
            new SecretMapping("APP_JWT_SECRET_FILE", List.of("APP_JWT_SECRET", "app.jwt.secret")),
            new SecretMapping("WEBHOOK_HMAC_SECRET_FILE", List.of("WEBHOOK_HMAC_SECRET", "inventory.webhook.hmac-secret")),
            new SecretMapping("FORECASTING_API_KEY_FILE", List.of("FORECASTING_API_KEY", "inventory.forecasting.api-key")),
            new SecretMapping("METRICS_SCRAPE_TOKEN_FILE", List.of("METRICS_SCRAPE_TOKEN")),
            new SecretMapping("SPRING_DATASOURCE_PASSWORD_FILE", List.of("SPRING_DATASOURCE_PASSWORD", "spring.datasource.password")),
            new SecretMapping("DB_PASSWORD_FILE", List.of("SPRING_DATASOURCE_PASSWORD", "spring.datasource.password")),
            new SecretMapping("GRPC_INTERNAL_AUTH_TOKEN_FILE", List.of("GRPC_INTERNAL_AUTH_TOKEN", "grpc.internal.auth-token"))
    );

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Map<String, Object> resolvedSecrets = new HashMap<>();

        for (SecretMapping mapping : SECRET_MAPPINGS) {
            String fileEnvVal = environment.getProperty(mapping.fileEnvVar());
            if (fileEnvVal != null && !fileEnvVal.trim().isEmpty()) {
                Path filePath = Paths.get(fileEnvVal.trim());
                if (Files.exists(filePath) && Files.isReadable(filePath)) {
                    try {
                        String secretValue = Files.readString(filePath, StandardCharsets.UTF_8).trim();
                        for (String targetProperty : mapping.targetProperties()) {
                            resolvedSecrets.put(targetProperty, secretValue);
                        }
                    } catch (IOException e) {
                        System.err.println("WARN: Failed to read secret file from " + fileEnvVal + ": " + e.getMessage());
                    }
                }
            }
        }

        if (!resolvedSecrets.isEmpty()) {
            environment.getPropertySources().addFirst(new MapPropertySource(PROPERTY_SOURCE_NAME, resolvedSecrets));
        }
    }

    @Override
    public int getOrder() {
        return Ordered.HIGHEST_PRECEDENCE;
    }

    public record SecretMapping(String fileEnvVar, List<String> targetProperties) {}
}
