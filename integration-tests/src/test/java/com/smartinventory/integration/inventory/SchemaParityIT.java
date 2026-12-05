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
