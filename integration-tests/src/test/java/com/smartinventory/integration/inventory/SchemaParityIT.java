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
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.JdbcDatabaseContainer;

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
class SchemaParityIT {

    private static final String targetDb;
    private static JdbcDatabaseContainer<?> isolatedContainer;
    private static Throwable dockerFailureCause;

    static {
        String dbProp = System.getProperty("dbMatrix", "h2").toLowerCase().trim();
        if (dbProp.contains(",")) {
            dbProp = dbProp.split(",")[0].trim();
        }
        targetDb = dbProp;

        if (!"h2".equals(targetDb) && AbstractDatabaseIT.isDockerAvailable()) {
            try {
                isolatedContainer = AbstractDatabaseIT.createContainer(targetDb);
                isolatedContainer.start();
            } catch (Exception e) {
                dockerFailureCause = e;
                isolatedContainer = null;
            }
        }
    }

    @BeforeAll
    static void checkDockerRequirement() {
        if (!"h2".equals(targetDb) && isolatedContainer == null) {
            boolean failFast = "true".equalsIgnoreCase(System.getenv("CI"))
                    || Boolean.getBoolean("requireDocker");
            if (failFast) {
                throw new AssertionError("SchemaParityIT could not start container for '" + targetDb + "'", dockerFailureCause);
            }
        }
    }

    @AfterAll
    static void stopIsolatedContainer() {
        if (isolatedContainer != null) {
            isolatedContainer.stop();
        }
    }

    @DynamicPropertySource
    static void configureParityDatabase(DynamicPropertyRegistry registry) {
        if (isolatedContainer != null && isolatedContainer.isRunning()) {
            registry.add("spring.datasource.url", isolatedContainer::getJdbcUrl);
            registry.add("spring.datasource.username", isolatedContainer::getUsername);
            registry.add("spring.datasource.password", isolatedContainer::getPassword);
            registry.add("spring.datasource.driver-class-name", isolatedContainer::getDriverClassName);
            registry.add("spring.jpa.database-platform", () -> "");
            registry.add("inventory.database.type", () -> AbstractDatabaseIT.mapDbTypeEnum(targetDb));
        } else {
            registry.add("spring.datasource.url", () -> "jdbc:h2:mem:schema_parity_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL");
            registry.add("spring.datasource.driver-class-name", () -> "org.h2.Driver");
            registry.add("spring.datasource.username", () -> "sa");
            registry.add("spring.datasource.password", () -> "password");
            registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.H2Dialect");
        }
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
