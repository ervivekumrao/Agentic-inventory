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

import org.junit.jupiter.api.BeforeAll;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.DockerClientFactory;
import org.testcontainers.containers.Db2Container;
import org.testcontainers.containers.JdbcDatabaseContainer;
import org.testcontainers.containers.MSSQLServerContainer;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.oracle.OracleContainer;
import org.testcontainers.containers.PostgreSQLContainer;

import java.util.Set;

public abstract class AbstractDatabaseIT {

    private static final Logger log = LoggerFactory.getLogger(AbstractDatabaseIT.class);
    protected static final JdbcDatabaseContainer<?> databaseContainer;
    protected static final String targetDb;
    protected static final boolean dockerAvailable;
    protected static Throwable dockerFailureCause;

    private static final Set<String> SUPPORTED_DATABASES = Set.of(
            "postgresql", "mysql", "mariadb", "sqlserver", "oracle", "db2", "h2"
    );

    static {
        String dbProp = System.getProperty("dbMatrix", "h2").toLowerCase().trim();
        if (dbProp.contains(",")) {
            dbProp = dbProp.split(",")[0].trim();
        }
        targetDb = dbProp;

        if (!SUPPORTED_DATABASES.contains(targetDb)) {
            throw new IllegalArgumentException("Unsupported -PdbMatrix value: '" + targetDb + "'. Allowed values: " + SUPPORTED_DATABASES);
        }

        if ("h2".equals(targetDb)) {
            dockerAvailable = false;
            log.info("Running integration test suite against embedded H2 database (basic mode).");
        } else {
            dockerAvailable = isDockerAvailable();
        }
        JdbcDatabaseContainer<?> container = null;

        if (!"h2".equals(targetDb) && dockerAvailable) {
            try {
                container = createContainer(targetDb);
                container.start();
                log.info("Testcontainers database [{}] started successfully. JDBC URL: {}", targetDb, container.getJdbcUrl());
            } catch (Exception e) {
                dockerFailureCause = e;
                log.error("Failed to start Testcontainers container for target database '{}': {}", targetDb, e.getMessage(), e);
                container = null;
            }
        } else if (!"h2".equals(targetDb)) {
            log.warn("Non-H2 database target '{}' requested via -PdbMatrix, but Docker is not available.", targetDb);
        }
        databaseContainer = container;
    }

    public static JdbcDatabaseContainer<?> createContainer(String db) {
        return switch (db) {
            case "mysql" -> {
                log.info("Starting Testcontainers MySQL 8.4 container...");
                yield new MySQLContainer<>("mysql:8.4")
                        .withDatabaseName("integrationdb")
                        .withUsername("testuser")
                        .withPassword("testpass");
            }
            case "mariadb" -> {
                log.info("Starting Testcontainers MariaDB 11 container...");
                yield new MariaDBContainer<>("mariadb:11")
                        .withDatabaseName("integrationdb")
                        .withUsername("testuser")
                        .withPassword("testpass");
            }
            case "sqlserver" -> {
                log.info("Starting Testcontainers SQL Server 2022 container...");
                yield new MSSQLServerContainer<>("mcr.microsoft.com/mssql/server:2022-latest")
                        .acceptLicense()
                        .withEnv("MSSQL_PID", "Express")
                        .withPassword("Password123!");
            }
            case "oracle" -> {
                log.info("Starting Testcontainers Oracle 23 Free container...");
                yield new OracleContainer("gvenzl/oracle-free:23-slim")
                        .withDatabaseName("integrationdb")
                        .withUsername("testuser")
                        .withPassword("testpass");
            }
            case "db2" -> {
                log.info("Starting Testcontainers DB2 container...");
                yield new Db2Container("icr.io/db2_community/db2")
                        .acceptLicense()
                        .withDatabaseName("integrationdb")
                        .withUsername("testuser")
                        .withPassword("testpass")
                        .withEnv("AUTOCONFIG", "false")
                        .withEnv("ARCHIVE_LOGS", "false");
            }
            default -> {
                log.info("Starting Testcontainers PostgreSQL 16 container...");
                yield new PostgreSQLContainer<>("postgres:16-alpine")
                        .withDatabaseName("integrationdb")
                        .withUsername("testuser")
                        .withPassword("testpass")
                        .withCommand("postgres", "-c", "fsync=off", "-c", "max_connections=300");
            }
        };
    }

    @BeforeAll
    static void checkDockerRequirement() {
        verifyDockerRequirement();
    }

    public static void verifyDockerRequirement() {
        if (!"h2".equals(targetDb) && databaseContainer == null) {
            boolean failFast = "true".equalsIgnoreCase(System.getenv("CI"))
                    || Boolean.getBoolean("requireDocker");
            String message = "Testcontainers container is not running for target database '" + targetDb + "'.";
            if (failFast) {
                throw new AssertionError(message + " Failing fast because CI=true or -DrequireDocker=true.", dockerFailureCause);
            }
            log.warn("{} Integration test suite executing against embedded H2 database in fallback mode.", message);
        }
    }

    public static JdbcDatabaseContainer<?> getDatabaseContainer() {
        return databaseContainer;
    }

    public static String getTargetDb() {
        return targetDb;
    }

    public static boolean isDockerAvailable() {
        try {
            DockerClientFactory.instance().client();
            return true;
        } catch (Throwable t) {
            dockerFailureCause = t;
            log.warn("Docker is not available via Testcontainers DockerClientFactory: {}", t.getMessage(), t);
            return false;
        }
    }

    public static String mapDbTypeEnum(String db) {
        return switch (db) {
            case "mysql", "mariadb" -> "MYSQL";
            case "sqlserver" -> "MSSQL";
            case "oracle" -> "ORACLE";
            case "db2" -> "DB2";
            default -> "POSTGRESQL";
        };
    }

    @DynamicPropertySource
    static void configureDatabaseProperties(DynamicPropertyRegistry registry) {
        if (databaseContainer != null && databaseContainer.isRunning()) {
            registry.add("spring.datasource.url", databaseContainer::getJdbcUrl);
            registry.add("spring.datasource.username", databaseContainer::getUsername);
            registry.add("spring.datasource.password", databaseContainer::getPassword);
            registry.add("spring.datasource.driver-class-name", databaseContainer::getDriverClassName);
            registry.add("spring.jpa.database-platform", () -> "");
            registry.add("inventory.database.type", () -> mapDbTypeEnum(targetDb));
        }
    }
}
