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

/**
 * R4-8: Authoritative registry of supported database engines, CI-tested versions,
 * minimum accepted (untested floor) versions, tiers, and engine conditions.
 * Kept synchronized with docs/DATABASE_SUPPORT.md via SupportedDatabaseDocParityTest.
 */
public enum SupportedDatabase {
    POSTGRESQL(
            "PostgreSQL",
            "16",
            "12.0",
            12,
            0,
            DatabaseType.POSTGRESQL,
            DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
            DbCapabilities.DbMaturity.CERTIFIED,
            "FOR UPDATE SKIP LOCKED supported; Hibernate 6.6 & Flyway minimum 12.0"
    ),
    MYSQL(
            "MySQL",
            "8.4 LTS",
            "8.0",
            8,
            0,
            DatabaseType.MYSQL,
            DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
            DbCapabilities.DbMaturity.CERTIFIED,
            "All tables must use InnoDB; @@binlog_format must not be STATEMENT (use ROW or MIXED)"
    ),
    MARIADB(
            "MariaDB",
            "11",
            "10.6",
            10,
            6,
            DatabaseType.MYSQL,
            DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
            DbCapabilities.DbMaturity.CERTIFIED,
            "All tables must use InnoDB (non-InnoDB ignores SKIP LOCKED); uses MariaDBDialect + MYSQL SQL dialect"
    ),
    MSSQL(
            "SQL Server",
            "2022",
            "2012 (11.0)",
            11,
            0,
            DatabaseType.MSSQL,
            DbCapabilities.SkipLockedSyntax.READPAST,
            DbCapabilities.DbMaturity.SUPPORTED,
            "WITH (UPDLOCK, READPAST, ROWLOCK); reservation isolation must be READ_COMMITTED or REPEATABLE_READ"
    ),
    ORACLE(
            "Oracle",
            "23 Free",
            "19c (19.0)",
            19,
            0,
            DatabaseType.ORACLE,
            DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
            DbCapabilities.DbMaturity.EXPERIMENTAL,
            "Subquery ROWNUM + FOR UPDATE SKIP LOCKED; BYO ojdbc11 driver"
    ),
    DB2(
            "IBM Db2",
            "11.5 LUW",
            "11.5.4",
            11,
            5,
            DatabaseType.DB2,
            DbCapabilities.SkipLockedSyntax.DB2_SKIP_LOCKED_DATA,
            DbCapabilities.DbMaturity.EXPERIMENTAL,
            "Row-organized tables only; CS or RS isolation required; conditional UPDATE claim confirmation; BYO jcc driver"
    ),
    H2(
            "H2",
            "2.3.232",
            "2.2.220",
            2,
            2,
            DatabaseType.POSTGRESQL,
            DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED,
            DbCapabilities.DbMaturity.TEST_ONLY,
            "MODE=PostgreSQL only; blocked when spring.profiles.active includes prod"
    );

    private final String engine;
    private final String testedVersion;
    private final String minimumVersion;
    private final int minimumMajor;
    private final int minimumMinor;
    private final DatabaseType dialectType;
    private final DbCapabilities.SkipLockedSyntax skipLockedSyntax;
    private final DbCapabilities.DbMaturity tier;
    private final String conditions;

    SupportedDatabase(
            String engine,
            String testedVersion,
            String minimumVersion,
            int minimumMajor,
            int minimumMinor,
            DatabaseType dialectType,
            DbCapabilities.SkipLockedSyntax skipLockedSyntax,
            DbCapabilities.DbMaturity tier,
            String conditions
    ) {
        this.engine = engine;
        this.testedVersion = testedVersion;
        this.minimumVersion = minimumVersion;
        this.minimumMajor = minimumMajor;
        this.minimumMinor = minimumMinor;
        this.dialectType = dialectType;
        this.skipLockedSyntax = skipLockedSyntax;
        this.tier = tier;
        this.conditions = conditions;
    }

    public String getEngine() {
        return engine;
    }

    public String getTestedVersion() {
        return testedVersion;
    }

    public String getMinimumVersion() {
        return minimumVersion;
    }

    public int getMinimumMajor() {
        return minimumMajor;
    }

    public int getMinimumMinor() {
        return minimumMinor;
    }

    public DatabaseType getDialectType() {
        return dialectType;
    }

    public DbCapabilities.SkipLockedSyntax getSkipLockedSyntax() {
        return skipLockedSyntax;
    }

    public DbCapabilities.DbMaturity getTier() {
        return tier;
    }

    public String getConditions() {
        return conditions;
    }

    public boolean supportsVersion(int majorVersion, int minorVersion) {
        return majorVersion > minimumMajor
                || (majorVersion == minimumMajor && minorVersion >= minimumMinor);
    }
}
