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

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ProdMongoSecurityValidatorTest {

    @Test
    void devProfile_allowsUnauthenticatedPlaintextMongo() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("dev");
        env.setProperty("spring.data.mongodb.uri", "mongodb://localhost:27017/catalog");

        assertDoesNotThrow(() -> new ProdMongoSecurityValidator(env).validate());
    }

    @Test
    void prodProfile_rejectsMongoUriWithoutAuthOrTls() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("spring.data.mongodb.uri", "mongodb://mongodb:27017/catalog");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new ProdMongoSecurityValidator(env).validate());
        assertTrue(ex.getMessage().contains("spring.data.mongodb.uri"));
        assertTrue(ex.getMessage().contains("TLS"));
    }

    @Test
    void prodProfile_allowsAuthenticatedTlsMongoUri() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        env.setProperty("spring.data.mongodb.uri", "mongodb://appuser:strongpass@mongodb.internal:27017/catalog?tls=true");
        env.setProperty("grpc.internal.auth-token", "prod-grpc-internal-token-strong-value");

        assertDoesNotThrow(() -> new ProdMongoSecurityValidator(env).validate());

        MockEnvironment srvEnv = new MockEnvironment();
        srvEnv.setActiveProfiles("prod");
        srvEnv.setProperty("spring.data.mongodb.uri", "mongodb+srv://appuser:strongpass@cluster0.internal/catalog");
        srvEnv.setProperty("grpc.internal.auth-token", "prod-grpc-internal-token-strong-value");

        assertDoesNotThrow(() -> new ProdMongoSecurityValidator(srvEnv).validate());
    }

    @Test
    void prodProfile_validatesHostStyleMongoConfig() {
        MockEnvironment missing = new MockEnvironment();
        missing.setActiveProfiles("prod");
        missing.setProperty("spring.data.mongodb.host", "mongodb.internal");
        missing.setProperty("grpc.internal.auth-token", "internal-secret-token");

        IllegalStateException ex = assertThrows(IllegalStateException.class,
                () -> new ProdMongoSecurityValidator(missing).validate());
        assertTrue(ex.getMessage().contains("spring.data.mongodb.username"));
        assertTrue(ex.getMessage().contains("spring.data.mongodb.ssl.enabled"));
        assertTrue(ex.getMessage().contains("grpc.internal.auth-token"));

        MockEnvironment valid = new MockEnvironment();
        valid.setActiveProfiles("prod");
        valid.setProperty("spring.data.mongodb.host", "mongodb.internal");
        valid.setProperty("spring.data.mongodb.username", "appuser");
        valid.setProperty("spring.data.mongodb.password", "strongpass");
        valid.setProperty("spring.data.mongodb.ssl.enabled", "true");
        valid.setProperty("grpc.internal.auth-token", "prod-grpc-internal-token-strong-value");

        assertDoesNotThrow(() -> new ProdMongoSecurityValidator(valid).validate());
    }
}
