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

package com.smartinventory.inventory.db;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;

@Component
public class DbCapabilityProbe {

    private static final Logger log = LoggerFactory.getLogger(DbCapabilityProbe.class);

    private final DataSource dataSource;
    private volatile DbCapabilities cachedCapabilities;

    public DbCapabilityProbe(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public DbCapabilities probeCapabilities() {
        if (cachedCapabilities != null) {
            return cachedCapabilities;
        }
        synchronized (this) {
            if (cachedCapabilities != null) {
                return cachedCapabilities;
            }
            cachedCapabilities = doProbe();
            return cachedCapabilities;
        }
    }

    private DbCapabilities doProbe() {
        if (dataSource == null) {
            return new DbCapabilities("H2", DatabaseType.POSTGRESQL, 2, 0, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.BASIC);
        }

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            String productName = metaData.getDatabaseProductName();
            int majorVersion = metaData.getDatabaseMajorVersion();
            int minorVersion = metaData.getDatabaseMinorVersion();

            return evaluateCapabilities(productName, majorVersion, minorVersion);
        } catch (SQLException e) {
            log.warn("Failed to inspect DatabaseMetaData from DataSource: {}. Defaulting to BASIC capability.", e.getMessage());
            return new DbCapabilities("H2", DatabaseType.POSTGRESQL, 0, 0, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.BASIC);
        }
    }

    public static DbCapabilities evaluateCapabilities(String productName, int majorVersion, int minorVersion) {
        String pName = (productName != null) ? productName.toLowerCase() : "";

        if (pName.contains("postgres")) {
            return new DbCapabilities(
                    productName, DatabaseType.POSTGRESQL, majorVersion, minorVersion,
                    true, DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
                    DbCapabilities.DbMaturity.CERTIFIED
            );
        }

        if (pName.contains("mariadb")) {
            boolean supportsSkipLocked = (majorVersion > 10) || (majorVersion == 10 && minorVersion >= 6);
            return new DbCapabilities(
                    productName, DatabaseType.MYSQL, majorVersion, minorVersion,
                    supportsSkipLocked,
                    supportsSkipLocked ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supportsSkipLocked ? DbCapabilities.DbMaturity.CERTIFIED : DbCapabilities.DbMaturity.BASIC
            );
        }

        if (pName.contains("mysql")) {
            boolean supportsSkipLocked = (majorVersion >= 8);
            return new DbCapabilities(
                    productName, DatabaseType.MYSQL, majorVersion, minorVersion,
                    supportsSkipLocked,
                    supportsSkipLocked ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supportsSkipLocked ? DbCapabilities.DbMaturity.CERTIFIED : DbCapabilities.DbMaturity.BASIC
            );
        }

        if (pName.contains("sql server") || pName.contains("microsoft")) {
            return new DbCapabilities(
                    productName, DatabaseType.MSSQL, majorVersion, minorVersion,
                    true, DbCapabilities.SkipLockedSyntax.READPAST,
                    DbCapabilities.DbMaturity.SUPPORTED
            );
        }

        if (pName.contains("oracle")) {
            return new DbCapabilities(
                    productName, DatabaseType.ORACLE, majorVersion, minorVersion,
                    true, DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
                    DbCapabilities.DbMaturity.EXPERIMENTAL
            );
        }

        if (pName.contains("db2")) {
            return new DbCapabilities(
                    productName, DatabaseType.DB2, majorVersion, minorVersion,
                    true, DbCapabilities.SkipLockedSyntax.DB2_SKIP_LOCKED_DATA,
                    DbCapabilities.DbMaturity.EXPERIMENTAL
            );
        }

        return new DbCapabilities(
                productName != null ? productName : "H2/Embedded",
                DatabaseType.POSTGRESQL,
                majorVersion, minorVersion,
                false, DbCapabilities.SkipLockedSyntax.NONE,
                DbCapabilities.DbMaturity.BASIC
        );
    }
}
