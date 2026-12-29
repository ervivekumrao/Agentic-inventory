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

package com.ai.integration.inventory;

import com.ai.integration.support.AbstractDatabaseIT;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.JdbcDatabaseContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * HD-8: Verifies staged Flyway schema upgrade on real database containers:
 * applies migrations V1..V14, inserts sample data, upgrades to latest (V15+),
 * validates checksums, and verifies existing data and new audit columns.
 */
class MigrationUpgradeIT {

    @BeforeAll
    static void checkDockerRequirement() {
        AbstractDatabaseIT.verifyDockerRequirement();
    }

    @Test
    @DisplayName("Applies V1..V14 with sample rows, upgrades to latest, and validates Flyway checksums")
    void upgradeFromV14ToLatest_preservesDataAndPassesValidation() throws Exception {
        String targetDb = AbstractDatabaseIT.getTargetDb();
        Assumptions.assumeFalse("h2".equals(targetDb),
                "MigrationUpgradeIT targets real database containers via -PdbMatrix=postgresql|mysql|mariadb|...");

        JdbcDatabaseContainer<?> container = AbstractDatabaseIT.getDatabaseContainer();
        Assumptions.assumeTrue(container != null && container.isRunning(),
                "Database container is not running for targetDb=" + targetDb);

        String vendorFolder = "mariadb".equals(targetDb) ? "mysql" : targetDb;
        String location = "classpath:db/migration/" + vendorFolder;
        String jdbcUrl = prepareIsolatedUrl(targetDb, container.getJdbcUrl(), container.getUsername(), container.getPassword());
        String schema = "postgresql".equals(targetDb) ? "migration_upgrade" : null;

        org.flywaydb.core.api.configuration.FluentConfiguration baseConfig = Flyway.configure()
                .dataSource(jdbcUrl, container.getUsername(), container.getPassword())
                .locations(location)
                .cleanDisabled(true);
        if (schema != null) {
            baseConfig.schemas(schema);
        }

        // Step 1: Migrate only up to V14
        Flyway v14Flyway = baseConfig.target(MigrationVersion.fromVersion("14")).load();
        var v14Result = v14Flyway.migrate();
        assertTrue(v14Result.migrationsExecuted > 0, "Expected V1..V14 migrations to execute");

        // Step 2: Insert pre-upgrade sample data
        try (Connection conn = DriverManager.getConnection(jdbcUrl, container.getUsername(), container.getPassword());
             PreparedStatement insert = conn.prepareStatement(
                     "INSERT INTO inventory_items (sku, quantity, reserved_quantity, reorder_threshold, warehouse_location, version) "
                             + "VALUES ('UPGRADE-SKU-1', 42, 0, 10, 'WH-1', 0)")) {
            assertEquals(1, insert.executeUpdate());
        }

        // Step 3: Upgrade from V14 to LATEST (V15, V16, ...)
        Flyway latestFlyway = baseConfig.target(MigrationVersion.LATEST).load();
        var upgradeResult = latestFlyway.migrate();
        assertTrue(upgradeResult.migrationsExecuted >= 2,
                "Expected at least V15 and V16 to execute during upgrade, got: " + upgradeResult.migrationsExecuted);
        latestFlyway.validate();

        // Step 4: Confirm existing row survived and V16 audit columns work
        try (Connection conn = DriverManager.getConnection(jdbcUrl, container.getUsername(), container.getPassword())) {
            try (PreparedStatement select = conn.prepareStatement(
                    "SELECT quantity FROM inventory_items WHERE sku = 'UPGRADE-SKU-1'");
                 ResultSet rs = select.executeQuery()) {
                assertTrue(rs.next(), "Pre-upgrade inventory item must exist after upgrade");
                assertEquals(42, rs.getInt("quantity"));
            }

            try (PreparedStatement insertAudit = conn.prepareStatement(
                    "INSERT INTO audit_events (actor, action, entity_type, entity_id, details, request_id, client_ip, user_agent) "
                            + "VALUES ('upgrade-it', 'UPGRADE_CHECK', 'SYSTEM', 'v16', 'ok', 'req-1', '127.0.0.1', 'MigrationUpgradeIT')")) {
                assertEquals(1, insertAudit.executeUpdate());
            }
        }
    }

    private static String prepareIsolatedUrl(String targetDb, String baseUrl, String user, String password) throws Exception {
        if ("postgresql".equals(targetDb)) {
            try (Connection conn = DriverManager.getConnection(baseUrl, user, password);
                 Statement st = conn.createStatement()) {
                st.execute("DROP SCHEMA IF EXISTS migration_upgrade CASCADE");
                st.execute("CREATE SCHEMA migration_upgrade");
            }
            String sep = baseUrl.contains("?") ? "&" : "?";
            return baseUrl + sep + "currentSchema=migration_upgrade";
        }
        if ("mysql".equals(targetDb) || "mariadb".equals(targetDb)) {
            try (Connection conn = DriverManager.getConnection(baseUrl, "root", password);
                 Statement st = conn.createStatement()) {
                st.execute("DROP DATABASE IF EXISTS migration_upgrade");
                st.execute("CREATE DATABASE migration_upgrade");
                st.execute("GRANT ALL PRIVILEGES ON migration_upgrade.* TO '" + user + "'@'%'");
                st.execute("FLUSH PRIVILEGES");
            }
            int q = baseUrl.indexOf('?');
            String prefix = q >= 0 ? baseUrl.substring(0, q) : baseUrl;
            String query = q >= 0 ? baseUrl.substring(q) : "";
            int lastSlash = prefix.lastIndexOf('/');
            return prefix.substring(0, lastSlash + 1) + "migration_upgrade" + query;
        }
        return baseUrl;
    }
}
