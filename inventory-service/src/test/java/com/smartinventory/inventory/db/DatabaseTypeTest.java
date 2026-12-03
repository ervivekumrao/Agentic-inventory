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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class DatabaseTypeTest {

    @ParameterizedTest(name = "Product name: {0} => DatabaseType: {1}")
    @CsvSource({
            "PostgreSQL, POSTGRESQL",
            "postgres, POSTGRESQL",
            "MySQL, MYSQL",
            "mysql, MYSQL",
            "MariaDB, MYSQL",
            "mariadb, MYSQL",
            "Microsoft SQL Server, MSSQL",
            "SQL Server, MSSQL",
            "Oracle, ORACLE",
            "DB2/LINUXX8664, DB2",
            "DB2, DB2",
            "H2, POSTGRESQL",
            "H2/Embedded, POSTGRESQL"
    })
    @DisplayName("fromProductName resolves real JDBC product names correctly")
    void testFromProductNameValid(String jdbcProductName, DatabaseType expectedType) {
        DatabaseType resolved = DatabaseType.fromProductName(jdbcProductName);
        assertEquals(expectedType, resolved);
    }

    @Test
    @DisplayName("fromProductName throws IllegalArgumentException for unknown product")
    void testFromProductNameUnknownThrows() {
        assertThrows(IllegalArgumentException.class, () -> DatabaseType.fromProductName("UnsupportedDB"));
    }

    @Test
    @DisplayName("fromProductName throws IllegalArgumentException for null or empty string")
    void testFromProductNameNullOrEmptyThrows() {
        assertThrows(IllegalArgumentException.class, () -> DatabaseType.fromProductName(null));
        assertThrows(IllegalArgumentException.class, () -> DatabaseType.fromProductName("   "));
    }

    @Test
    @DisplayName("fromString parses enum string values with PostgreSQL fallback")
    void testFromString() {
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString("POSTGRESQL"));
        assertEquals(DatabaseType.MYSQL, DatabaseType.fromString("mysql"));
        assertEquals(DatabaseType.MSSQL, DatabaseType.fromString("MSSQL"));
        assertEquals(DatabaseType.ORACLE, DatabaseType.fromString("oracle"));
        assertEquals(DatabaseType.DB2, DatabaseType.fromString("db2"));
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString("invalid"));
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString(null));
    }
}
