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

package com.smartinventory.inventory.db.dialect;

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.security.sqli.SqlInjectionException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class QueryDialectTest {

    private QueryDialectFactory factory;

    @BeforeEach
    void setUp() {
        factory = new QueryDialectFactory();
    }

    @Test
    void testPostgresDialect() {
        QueryDialect dialect = factory.getDialect(DatabaseType.POSTGRESQL);
        assertEquals(DatabaseType.POSTGRESQL, dialect.getDatabaseType());
        assertEquals(" LIMIT ? OFFSET ?", dialect.getPaginationClause(10, 0));
        assertArrayEquals(new Object[]{10, 0}, dialect.getPaginationParameters(10, 0));
        assertTrue(dialect.getTopStockItemsQuery(5).toLowerCase().contains("limit ?"));
        assertArrayEquals(new Object[]{5}, dialect.getTopStockItemsParameters(5));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("LIMIT ? FOR UPDATE SKIP LOCKED"));
        assertNotNull(dialect.getInventorySummaryQuery());
    }

    @Test
    void testMySqlDialect() {
        QueryDialect dialect = factory.getDialect(DatabaseType.MYSQL);
        assertEquals(DatabaseType.MYSQL, dialect.getDatabaseType());
        assertEquals(" LIMIT ? OFFSET ?", dialect.getPaginationClause(10, 5));
        assertArrayEquals(new Object[]{10, 5}, dialect.getPaginationParameters(10, 5));
        assertTrue(dialect.getTopStockItemsQuery(5).toLowerCase().contains("limit ?"));
        assertArrayEquals(new Object[]{5}, dialect.getTopStockItemsParameters(5));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("LIMIT ? FOR UPDATE SKIP LOCKED"));
    }

    @Test
    void testOracleDialect() {
        QueryDialect dialect = factory.getDialect(DatabaseType.ORACLE);
        assertEquals(DatabaseType.ORACLE, dialect.getDatabaseType());
        assertEquals(" OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", dialect.getPaginationClause(10, 5));
        assertArrayEquals(new Object[]{5, 10}, dialect.getPaginationParameters(10, 5));
        assertTrue(dialect.getTopStockItemsQuery(5).contains("FETCH FIRST ? ROWS ONLY"));
        assertArrayEquals(new Object[]{5}, dialect.getTopStockItemsParameters(5));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("FETCH FIRST ? ROWS ONLY) FOR UPDATE SKIP LOCKED"));
    }

    @Test
    void testSqlServerDialect() {
        QueryDialect dialect = factory.getDialect(DatabaseType.MSSQL);
        assertEquals(DatabaseType.MSSQL, dialect.getDatabaseType());
        assertEquals(" OFFSET ? ROWS FETCH NEXT ? ROWS ONLY", dialect.getPaginationClause(10, 5));
        assertArrayEquals(new Object[]{5, 10}, dialect.getPaginationParameters(10, 5));
        assertTrue(dialect.getTopStockItemsQuery(5).contains("SELECT TOP (?)"));
        assertArrayEquals(new Object[]{5}, dialect.getTopStockItemsParameters(5));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("WITH (UPDLOCK, READPAST, ROWLOCK)"));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("SELECT TOP (?)"));
    }

    @Test
    void testDb2Dialect() {
        QueryDialect dialect = factory.getDialect(DatabaseType.DB2);
        assertEquals(DatabaseType.DB2, dialect.getDatabaseType());
        assertEquals(" OFFSET ? ROWS FETCH FIRST ? ROWS ONLY", dialect.getPaginationClause(10, 5));
        assertArrayEquals(new Object[]{5, 10}, dialect.getPaginationParameters(10, 5));
        assertTrue(dialect.getTopStockItemsQuery(5).contains("FETCH FIRST ? ROWS ONLY"));
        assertArrayEquals(new Object[]{5}, dialect.getTopStockItemsParameters(5));
        assertTrue(dialect.getReservationLockQuery("SKU-001", 5).contains("FETCH FIRST ? ROWS ONLY FOR UPDATE WITH RS USE AND KEEP UPDATE LOCKS SKIP LOCKED DATA"));
    }

    @Test
    void testDatabaseMetadata() {
        QueryDialect dialect = factory.getDialect(DatabaseType.POSTGRESQL);
        Map<String, Object> metadata = dialect.getDatabaseMetadata();
        assertEquals("POSTGRESQL", metadata.get("databaseType"));
        assertEquals(true, metadata.get("queryDslEngineActive"));
        assertEquals("Apache 2.0 (Permissive Open Source for all DBs)", metadata.get("licenseInfo"));
        assertNotNull(metadata.get("samplePaginationClause"));
        assertNotNull(metadata.get("sampleTopQuery"));
    }

    @Test
    void testCustomQueryWithoutJdbcTemplateReturnsEmpty() {
        QueryDialect dialect = factory.getDialect(DatabaseType.POSTGRESQL);
        assertTrue(dialect.executeCustomQuery("SELECT 1").isEmpty());
        assertEquals(0, dialect.executeCustomUpdate("UPDATE items SET qty = 1"));
    }

    @Test
    void testCustomQueryBlocksDestructiveInjection() {
        QueryDialect dialect = factory.getDialect(DatabaseType.POSTGRESQL);
        assertThrows(SqlInjectionException.class, () ->
                dialect.executeCustomQuery("SELECT * FROM items; DROP TABLE items"));
        assertThrows(SqlInjectionException.class, () ->
                dialect.executeCustomUpdate("UPDATE items SET qty = 1; TRUNCATE TABLE items"));
    }

    @Test
    void testInvalidPaginationThrowsException() {
        QueryDialect dialect = factory.getDialect(DatabaseType.POSTGRESQL);
        assertThrows(SqlInjectionException.class, () -> dialect.getPaginationClause(-1, 0));
        assertThrows(SqlInjectionException.class, () -> dialect.getPaginationClause(10, -5));
        assertThrows(SqlInjectionException.class, () -> dialect.getTopStockItemsQuery(0));
    }

    @Test
    void testCustomQueryWithJdbcTemplate() {
        JdbcTemplate mockJdbcTemplate = mock(JdbcTemplate.class);
        when(mockJdbcTemplate.queryForList(eq("SELECT * FROM items WHERE sku = ?"), eq("SKU-1")))
                .thenReturn(List.of(Map.of("sku", "SKU-1", "quantity", 100)));
        when(mockJdbcTemplate.update(eq("UPDATE items SET quantity = ? WHERE sku = ?"), eq(150), eq("SKU-1")))
                .thenReturn(1);

        PostgresQueryDialect postgresDialect = new PostgresQueryDialect(mockJdbcTemplate);

        List<Map<String, Object>> results = postgresDialect.executeCustomQuery("SELECT * FROM items WHERE sku = ?", "SKU-1");
        assertEquals(1, results.size());
        assertEquals("SKU-1", results.get(0).get("sku"));

        int rows = postgresDialect.executeCustomUpdate("UPDATE items SET quantity = ? WHERE sku = ?", 150, "SKU-1");
        assertEquals(1, rows);
    }

    @Test
    void testFactoryFallbackBehaviors() {
        QueryDialect dialectNull = factory.getDialect((DatabaseType) null);
        assertEquals(DatabaseType.POSTGRESQL, dialectNull.getDatabaseType());

        QueryDialect dialectStr = factory.getDialect("UNKNOWN_DB");
        assertEquals(DatabaseType.POSTGRESQL, dialectStr.getDatabaseType());
    }

    @Test
    void testDatabaseTypeFromString() {
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString(null));
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString("   "));
        assertEquals(DatabaseType.POSTGRESQL, DatabaseType.fromString("INVALID_DB"));
        assertEquals(DatabaseType.MYSQL, DatabaseType.fromString("mysql"));
        assertEquals(DatabaseType.ORACLE, DatabaseType.fromString("ORACLE"));
        assertEquals(DatabaseType.MSSQL, DatabaseType.fromString("mssql"));
        assertEquals(DatabaseType.DB2, DatabaseType.fromString("db2"));
    }
}
