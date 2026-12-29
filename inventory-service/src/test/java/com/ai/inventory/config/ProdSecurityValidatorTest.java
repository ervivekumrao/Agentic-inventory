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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProdSecurityValidatorTest {

    private static final String VALID_JWT = "ProdSecretKeyThatIsAtLeastThirtyTwoBytesLong!";
    private static final String VALID_WEBHOOK = "ProdWebhookHmacSecretThatIsAtLeast32Bytes!";

    private MockEnvironment validProdEnv() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("app.security.default-admin-password", "StrongAdmin#99");
        env.setProperty("app.security.default-manager-password", "StrongMgr#99");
        env.setProperty("app.security.default-operator-password", "StrongOps#99");
        env.setProperty("app.security.default-viewer-password", "StrongView#99");
        env.setProperty("inventory.webhook.secret", VALID_WEBHOOK);
        env.setProperty("catalog.service.url", "http://catalog-service:8082");
        env.setProperty("forecasting.service.url", "http://forecasting-service:8083");
        env.setProperty("grpc.internal.auth-token", "prod-grpc-internal-token-strong-value");
        return env;
    }

    @Test
    @DisplayName("Non-prod profile allows defaults without failing startup")
    void devProfile_allowsDefaults() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");

        ProdSecurityValidator validator = new ProdSecurityValidator(
                env, "", "*", "*", ProdSecurityValidator.DEV_WEBHOOK_SECRET, true);
        assertDoesNotThrow(validator::validate);
    }

    @Test
    @DisplayName("Prod profile succeeds when passwords, JWT secret, webhook secret, and CORS are hardened")
    void prodProfile_succeedsWithHardenedConfig() {
        ProdSecurityValidator validator = new ProdSecurityValidator(
                validProdEnv(),
                VALID_JWT,
                "https://inventory.example.com",
                "https://inventory.example.com",
                VALID_WEBHOOK,
                true
        );
        assertDoesNotThrow(validator::validate);
    }

    @Test
    @DisplayName("Prod profile refuses to start when any public default password is active")
    void prodProfile_refusesDefaultPassword() {
        MockEnvironment env = validProdEnv();
        env.setProperty("app.security.default-operator-password", "operator123");

        ProdSecurityValidator validator = new ProdSecurityValidator(
                env, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com");

        IllegalStateException ex = assertThrows(IllegalStateException.class, validator::validate);
        assertTrue(ex.getMessage().contains("default-operator-password"));
    }

    @Test
    @DisplayName("Prod profile refuses to start when JWT secret is blank or shorter than 32 bytes")
    void prodProfile_refusesBlankOrShortJwtSecret() {
        ProdSecurityValidator blankSecret = new ProdSecurityValidator(
                validProdEnv(), "   ", "https://inventory.example.com", "https://inventory.example.com");
        assertThrows(IllegalStateException.class, blankSecret::validate);

        ProdSecurityValidator shortSecret = new ProdSecurityValidator(
                validProdEnv(), "too-short", "https://inventory.example.com", "https://inventory.example.com");
        assertThrows(IllegalStateException.class, shortSecret::validate);
    }

    @Test
    @DisplayName("Prod profile refuses default, blank, or short webhook HMAC secret when webhooks enabled")
    void prodProfile_refusesDefaultBlankOrShortWebhookSecret() {
        ProdSecurityValidator defaultWebhook = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "https://inventory.example.com", "https://inventory.example.com",
                ProdSecurityValidator.DEV_WEBHOOK_SECRET, true);
        IllegalStateException defaultEx = assertThrows(IllegalStateException.class, defaultWebhook::validate);
        assertTrue(defaultEx.getMessage().contains("inventory.webhook.secret"));

        ProdSecurityValidator blankWebhook = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "https://inventory.example.com", "https://inventory.example.com",
                "   ", true);
        IllegalStateException blankEx = assertThrows(IllegalStateException.class, blankWebhook::validate);
        assertTrue(blankEx.getMessage().contains("inventory.webhook.secret"));

        ProdSecurityValidator shortWebhook = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "https://inventory.example.com", "https://inventory.example.com",
                "too-short-secret", true);
        IllegalStateException shortEx = assertThrows(IllegalStateException.class, shortWebhook::validate);
        assertTrue(shortEx.getMessage().contains("inventory.webhook.secret"));
    }

    @Test
    @DisplayName("Prod profile skips webhook secret check when webhooks are disabled")
    void prodProfile_skipsWebhookSecretCheckWhenDisabled() {
        ProdSecurityValidator disabledWebhook = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "https://inventory.example.com", "https://inventory.example.com",
                ProdSecurityValidator.DEV_WEBHOOK_SECRET, false);
        assertDoesNotThrow(disabledWebhook::validate);
    }

    @Test
    @DisplayName("Prod profile refuses to start when app CORS or management CORS is '*'")
    void prodProfile_refusesWildcardCors() {
        ProdSecurityValidator wildcardAppCors = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "*", "https://inventory.example.com");
        IllegalStateException appEx = assertThrows(IllegalStateException.class, wildcardAppCors::validate);
        assertTrue(appEx.getMessage().contains("CORS"));

        ProdSecurityValidator wildcardMgmtCors = new ProdSecurityValidator(
                validProdEnv(), VALID_JWT, "https://inventory.example.com", "*");
        IllegalStateException mgmtEx = assertThrows(IllegalStateException.class, wildcardMgmtCors::validate);
        assertTrue(mgmtEx.getMessage().contains("management.endpoints.web.cors.allowed-origins"));
    }

    @Test
    @DisplayName("Prod profile refuses Redis without auth or TLS, allows rediss:// with auth")
    void prodProfile_validatesRedisAuthAndTls() {
        MockEnvironment noAuthNoTls = validProdEnv();
        noAuthNoTls.setProperty("spring.data.redis.host", "redis.internal");
        ProdSecurityValidator failing = new ProdSecurityValidator(
                noAuthNoTls, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com");
        IllegalStateException ex = assertThrows(IllegalStateException.class, failing::validate);
        assertTrue(ex.getMessage().contains("spring.data.redis.password"));
        assertTrue(ex.getMessage().contains("spring.data.redis.ssl.enabled"));

        MockEnvironment secureUrl = validProdEnv();
        secureUrl.setProperty("spring.data.redis.url", "rediss://default:strongpass@redis.internal:6379");
        ProdSecurityValidator passing = new ProdSecurityValidator(
                secureUrl, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com");
        assertDoesNotThrow(passing::validate);
    }

    @Test
    @DisplayName("Prod profile refuses Kafka without SSL or SASL_SSL, allows SASL_SSL")
    void prodProfile_validatesKafkaTls() {
        MockEnvironment insecureKafka = validProdEnv();
        insecureKafka.setProperty("spring.kafka.bootstrap-servers", "kafka.internal:9092");
        ProdSecurityValidator failing = new ProdSecurityValidator(
                insecureKafka, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com");
        IllegalStateException ex = assertThrows(IllegalStateException.class, failing::validate);
        assertTrue(ex.getMessage().contains("spring.kafka.security.protocol"));

        MockEnvironment secureKafka = validProdEnv();
        secureKafka.setProperty("spring.kafka.bootstrap-servers", "kafka.internal:9093");
        secureKafka.setProperty("spring.kafka.security.protocol", "SASL_SSL");
        ProdSecurityValidator passing = new ProdSecurityValidator(
                secureKafka, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com");
        assertDoesNotThrow(passing::validate);
    }

    @Test
    @DisplayName("Prod profile refuses default or blank internal gRPC auth token")
    void prodProfile_refusesDefaultOrBlankGrpcToken() {
        MockEnvironment defaultToken = validProdEnv();
        defaultToken.setProperty("grpc.internal.auth-token", "internal-secret-token");
        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new ProdSecurityValidator(defaultToken, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com").validate());
        assertTrue(ex.getMessage().contains("grpc.internal.auth-token"));

        MockEnvironment blankToken = validProdEnv();
        blankToken.setProperty("grpc.internal.auth-token", "   ");
        IllegalStateException ex2 = assertThrows(IllegalStateException.class,
                () -> new ProdSecurityValidator(blankToken, VALID_JWT, "https://inventory.example.com", "https://inventory.example.com").validate());
        assertTrue(ex2.getMessage().contains("grpc.internal.auth-token"));
    }
}
