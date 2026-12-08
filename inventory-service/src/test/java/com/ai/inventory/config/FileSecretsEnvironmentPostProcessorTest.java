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

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.mock.env.MockEnvironment;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class FileSecretsEnvironmentPostProcessorTest {

    @Test
    void testFileWinsWhenSet(@TempDir Path tempDir) throws IOException {
        Path jwtSecretFile = tempDir.resolve("jwt_secret.txt");
        Files.writeString(jwtSecretFile, "secret-from-file-12345678901234567890\n");

        MockEnvironment env = new MockEnvironment();
        env.setProperty("APP_JWT_SECRET", "direct-env-secret");
        env.setProperty("APP_JWT_SECRET_FILE", jwtSecretFile.toAbsolutePath().toString());

        FileSecretsEnvironmentPostProcessor processor = new FileSecretsEnvironmentPostProcessor();
        processor.postProcessEnvironment(env, new SpringApplication());

        assertEquals("secret-from-file-12345678901234567890", env.getProperty("APP_JWT_SECRET"));
        assertEquals("secret-from-file-12345678901234567890", env.getProperty("app.jwt.secret"));
    }

    @Test
    void testFallbackWhenFileNotSet() {
        MockEnvironment env = new MockEnvironment();
        env.setProperty("APP_JWT_SECRET", "direct-env-secret");

        FileSecretsEnvironmentPostProcessor processor = new FileSecretsEnvironmentPostProcessor();
        processor.postProcessEnvironment(env, new SpringApplication());

        assertEquals("direct-env-secret", env.getProperty("APP_JWT_SECRET"));
        assertNull(env.getProperty("app.jwt.secret"));
    }
}
