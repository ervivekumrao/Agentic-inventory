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

package com.smartinventory.integration.inventory;

import com.smartinventory.integration.support.AbstractDatabaseIT;
import com.smartinventory.inventory.InventoryApplication;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.JdbcDatabaseContainer;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R3-C4: Verifies that Flyway migrations for the active database matrix vendor
 * match JPA entity mappings under Hibernate {@code ddl-auto=validate}, using an
 * isolated database/schema so {@code ddl-auto=create-drop} integration tests never collide.
 */
@SpringBootTest(
        classes = InventoryApplication.class,
        properties = {
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.jpa.defer-datasource-initialization=false"
        }
)
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SchemaParityIT {

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

    @BeforeAll
    static void checkDockerRequirement() {
        AbstractDatabaseIT.verifyDockerRequirement();
    }

    @DynamicPropertySource
    static void configureIsolatedParitySchema(DynamicPropertyRegistry registry) {
        JdbcDatabaseContainer<?> container = AbstractDatabaseIT.getDatabaseContainer();
        String targetDb = AbstractDatabaseIT.getTargetDb();
        if (container != null && container.isRunning()) {
            String baseUrl = container.getJdbcUrl();
            registry.add("spring.datasource.username", container::getUsername);
            registry.add("spring.datasource.password", container::getPassword);
            registry.add("spring.datasource.driver-class-name", container::getDriverClassName);
            registry.add("spring.jpa.database-platform", () -> "");
            registry.add("inventory.database.type", () -> AbstractDatabaseIT.mapDbTypeEnum(targetDb));
            registry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
            registry.add("spring.datasource.hikari.minimum-idle", () -> "1");

            switch (targetDb) {
                case "postgresql" -> {
                    preparePostgresParitySchema(baseUrl, container.getUsername(), container.getPassword());
                    String parityUrl = appendPostgresParam(baseUrl, "currentSchema=schema_parity");
                    registry.add("spring.datasource.url", () -> parityUrl);
                    registry.add("spring.flyway.schemas", () -> "schema_parity");
                    registry.add("spring.jpa.properties.hibernate.default_schema", () -> "schema_parity");
                }
                case "mysql", "mariadb" -> {
                    prepareMysqlParityDatabase(baseUrl, container.getUsername(), container.getPassword());
                    String parityUrl = replaceMysqlDatabase(baseUrl, "integrationdb_parity");
                    registry.add("spring.datasource.url", () -> parityUrl);
                }
                case "sqlserver" -> {
                    prepareSqlServerParityDatabase(baseUrl, container.getUsername(), container.getPassword());
                    String parityUrl = replaceSqlServerDatabase(baseUrl, "schema_parity_db");
                    registry.add("spring.datasource.url", () -> parityUrl);
                }
                case "db2" -> {
                    String parityUrl = appendDb2Property(baseUrl, "currentSchema=SCHEMA_PARITY");
                    registry.add("spring.datasource.url", () -> parityUrl);
                    registry.add("spring.flyway.schemas", () -> "SCHEMA_PARITY");
                    registry.add("spring.jpa.properties.hibernate.default_schema", () -> "SCHEMA_PARITY");
                }
                default -> registry.add("spring.datasource.url", container::getJdbcUrl);
            }
        } else {
            registry.add("spring.datasource.url", () -> "jdbc:h2:mem:schema_parity_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
            registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "password");
            registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
            registry.add("spring.datasource.hikari.maximum-pool-size", () -> "5");
            registry.add("spring.datasource.hikari.minimum-idle", () -> "1");
        }
    }

    private static void preparePostgresParitySchema(String baseUrl, String user, String password) {
        try (Connection conn = DriverManager.getConnection(baseUrl, user, password);
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE SCHEMA IF NOT EXISTS schema_parity");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize isolated PostgreSQL parity schema", e);
        }
    }

    private static String appendPostgresParam(String baseUrl, String param) {
        return baseUrl + (baseUrl.contains("?") ? "&" : "?") + param;
    }

    private static String appendDb2Property(String baseUrl, String prop) {
        int slashIdx = baseUrl.lastIndexOf('/');
        boolean hasProps = slashIdx >= 0 && baseUrl.indexOf(':', slashIdx) >= 0;
        if (!hasProps) {
            return baseUrl + ":" + prop + ";";
        }
        return baseUrl + (baseUrl.endsWith(";") ? "" : ";") + prop + ";";
    }

    private static void prepareMysqlParityDatabase(String baseUrl, String appUser, String password) {
        try (Connection conn = DriverManager.getConnection(baseUrl, "root", password);
             Statement stmt = conn.createStatement()) {
            stmt.execute("CREATE DATABASE IF NOT EXISTS integrationdb_parity");
            stmt.execute("GRANT ALL PRIVILEGES ON integrationdb_parity.* TO '" + appUser + "'@'%'");
            stmt.execute("FLUSH PRIVILEGES");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize isolated MySQL/MariaDB parity database", e);
        }
    }

    private static void prepareSqlServerParityDatabase(String baseUrl, String user, String password) {
        try (Connection conn = DriverManager.getConnection(baseUrl, user, password);
             Statement stmt = conn.createStatement()) {
            stmt.execute("IF DB_ID('schema_parity_db') IS NULL CREATE DATABASE schema_parity_db");
        } catch (Exception e) {
            throw new IllegalStateException("Failed to initialize isolated SQL Server parity database", e);
        }
    }

    private static String replaceMysqlDatabase(String baseUrl, String targetDbName) {
        int qIdx = baseUrl.indexOf('?');
        String prefix = qIdx >= 0 ? baseUrl.substring(0, qIdx) : baseUrl;
        String suffix = qIdx >= 0 ? baseUrl.substring(qIdx) : "";
        int lastSlash = prefix.lastIndexOf('/');
        return prefix.substring(0, lastSlash + 1) + targetDbName + suffix;
    }

    private static String replaceSqlServerDatabase(String baseUrl, String targetDbName) {
        if (baseUrl.contains("databaseName=")) {
            return baseUrl.replaceFirst("databaseName=[^;]+", "databaseName=" + targetDbName);
        }
        return baseUrl + (baseUrl.endsWith(";") ? "" : ";") + "databaseName=" + targetDbName;
    }

    @Test
    @DisplayName("Flyway migrations satisfy Hibernate ddl-auto=validate")
    void flywaySchemaMatchesJpaEntities() throws Exception {
        assertFalse(entityManagerFactory.getMetamodel().getEntities().isEmpty(),
                "Hibernate metamodel must validate JPA entities against Flyway schema");

        boolean foundFlywayHistory = false;
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            try (ResultSet rs = meta.getTables(conn.getCatalog(), null, "%", new String[]{"TABLE"})) {
                while (rs.next()) {
                    String tableName = rs.getString("TABLE_NAME");
                    if ("flyway_schema_history".equalsIgnoreCase(tableName)) {
                        foundFlywayHistory = true;
                        break;
                    }
                }
            }
        }
        assertTrue(foundFlywayHistory, "flyway_schema_history table must exist after Flyway migration");
    }
}
