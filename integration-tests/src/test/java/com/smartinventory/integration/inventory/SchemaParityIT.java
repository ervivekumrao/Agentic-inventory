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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * R3-C4: Verifies that Flyway migrations for the active database matrix vendor
 * match JPA entity mappings under Hibernate {@code ddl-auto=validate}.
 */
@SpringBootTest(
        classes = InventoryApplication.class,
        properties = {
                "spring.flyway.enabled=true",
                "spring.jpa.hibernate.ddl-auto=validate",
                "spring.jpa.defer-datasource-initialization=false"
        }
)
class SchemaParityIT extends AbstractDatabaseIT {

    @DynamicPropertySource
    static void configureParityDatabase(DynamicPropertyRegistry registry) {
        if (databaseContainer != null && databaseContainer.isRunning()) {
            String baseUrl = databaseContainer.getJdbcUrl();
            String parityUrl = getParityUrl(targetDb, baseUrl);
            registry.add("spring.datasource.url", () -> parityUrl);
            registry.add("spring.datasource.username", databaseContainer::getUsername);
            registry.add("spring.datasource.password", databaseContainer::getPassword);
            registry.add("spring.datasource.driver-class-name", databaseContainer::getDriverClassName);
            registry.add("spring.jpa.database-platform", () -> "");
            registry.add("inventory.database.type", () -> mapDbTypeEnum(targetDb));

            if ("postgresql".equals(targetDb) || "oracle".equals(targetDb) || "db2".equals(targetDb)) {
                registry.add("spring.flyway.schemas", () -> "schema_parity");
                registry.add("spring.jpa.properties.hibernate.default_schema", () -> "schema_parity");
            }
        } else {
            registry.add("spring.datasource.url", () -> "jdbc:h2:mem:schema_parity_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
            registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "password");
            registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        }
    }

    private static String getParityUrl(String db, String baseUrl) {
        return switch (db) {
            case "mysql", "mariadb" -> {
                if (baseUrl.contains("?")) {
                    yield baseUrl.replace("/integrationdb?", "/integrationdb_parity?createDatabaseIfNotExist=true&");
                }
                yield baseUrl.replace("/integrationdb", "/integrationdb_parity") + "?createDatabaseIfNotExist=true";
            }
            case "sqlserver" -> {
                if (baseUrl.contains("databaseName=")) {
                    yield baseUrl.replace("databaseName=integrationdb", "databaseName=schema_parity_db") + ";createDatabaseIfNotExist=true";
                }
                yield baseUrl + ";databaseName=schema_parity_db;createDatabaseIfNotExist=true";
            }
            default -> baseUrl;
        };
    }

    @Autowired
    private DataSource dataSource;

    @Autowired
    private EntityManagerFactory entityManagerFactory;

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
