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

package com.smartinventory.integration.support;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.containers.PostgreSQLContainer;

public abstract class AbstractDatabaseIT {

    private static final Logger log = LoggerFactory.getLogger(AbstractDatabaseIT.class);
    protected static final JdbcDatabaseContainer<?> databaseContainer;
    protected static final String targetDb;

    static {
        String matrix = System.getProperty("dbMatrix", "postgresql").toLowerCase();
        String primaryDb = matrix.split(",")[0].trim();
        targetDb = primaryDb;

        JdbcDatabaseContainer<?> container = null;
        if (!"h2".equals(primaryDb) && isDockerAvailable()) {
            try {
                if ("mysql".equals(primaryDb)) {
                    log.info("Starting Testcontainers MySQL 8.4 container...");
                    container = new MySQLContainer<>("mysql:8.4")
                            .withDatabaseName("integrationdb")
                            .withUsername("testuser")
                            .withPassword("testpass");
                } else if ("mariadb".equals(primaryDb)) {
                    log.info("Starting Testcontainers MariaDB 11 container...");
                    container = new MariaDBContainer<>("mariadb:11")
                            .withDatabaseName("integrationdb")
                            .withUsername("testuser")
                            .withPassword("testpass");
                } else {
                    log.info("Starting Testcontainers PostgreSQL 16 container...");
                    container = new PostgreSQLContainer<>("postgres:16-alpine")
                            .withDatabaseName("integrationdb")
                            .withUsername("testuser")
                            .withPassword("testpass");
                }
                container.start();
                log.info("Testcontainers database container started successfully. JDBC URL: {}", container.getJdbcUrl());
            } catch (Exception e) {
                log.warn("Could not start Testcontainers container: {}", e.getMessage());
                container = null;
            }
        }
        databaseContainer = container;
    }

    private static boolean isDockerAvailable() {
        try {
            DockerClientFactory.instance().client();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    @DynamicPropertySource
    static void configureDatabaseProperties(DynamicPropertyRegistry registry) {
        if (databaseContainer != null && databaseContainer.isRunning()) {
            registry.add("spring.datasource.url", databaseContainer::getJdbcUrl);
            registry.add("spring.datasource.username", databaseContainer::getUsername);
            registry.add("spring.datasource.password", databaseContainer::getPassword);
            registry.add("spring.datasource.driver-class-name", databaseContainer::getDriverClassName);
            registry.add("inventory.database.type", () -> targetDb.toUpperCase());

            if ("mysql".equals(targetDb) || "mariadb".equals(targetDb)) {
                registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.MySQLDialect");
            } else {
                registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
            }
        }
    }
}
