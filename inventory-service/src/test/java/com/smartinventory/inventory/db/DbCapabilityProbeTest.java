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

import com.smartinventory.inventory.config.ReservationProperties;
import com.smartinventory.inventory.db.dialect.QueryDialectFactory;
import com.smartinventory.inventory.repository.ReservationUnitLockDao;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.env.MockEnvironment;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class DbCapabilityProbeTest {

    @ParameterizedTest(name = "Product: {0}, Ver: {1}.{2} => skip-locked={3}, syntax={4}, maturity={5}")
    @CsvSource({
            "PostgreSQL, 16, 0, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "PostgreSQL, 12, 0, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "PostgreSQL, 11, 22, false, NONE, UNSUPPORTED",
            "MySQL, 8, 4, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MySQL, 8, 0, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MySQL, 5, 7, false, NONE, UNSUPPORTED",
            "MariaDB, 10, 6, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MariaDB, 11, 2, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MariaDB, 10, 5, false, NONE, UNSUPPORTED",
            "Microsoft SQL Server, 16, 0, true, READPAST, SUPPORTED",
            "Microsoft SQL Server, 11, 0, true, READPAST, SUPPORTED",
            "Microsoft SQL Server, 10, 50, false, NONE, UNSUPPORTED",
            "Oracle, 23, 0, true, FOR_UPDATE_SKIP_LOCKED, EXPERIMENTAL",
            "Oracle, 19, 0, true, FOR_UPDATE_SKIP_LOCKED, EXPERIMENTAL",
            "Oracle, 18, 0, false, NONE, UNSUPPORTED",
            "IBM DB2, 11, 5, true, DB2_SKIP_LOCKED_DATA, EXPERIMENTAL",
            "IBM DB2, 11, 1, false, NONE, UNSUPPORTED",
            "H2, 2, 3, true, FOR_UPDATE_SKIP_LOCKED, TEST_ONLY",
            "H2, 2, 2, true, FOR_UPDATE_SKIP_LOCKED, TEST_ONLY",
            "H2, 2, 1, false, NONE, UNSUPPORTED"
    })
    @DisplayName("Evaluate database capabilities for vendor and minimum version matrix")
    void testEvaluateCapabilities(
            String productName,
            int majorVersion,
            int minorVersion,
            boolean expectedSkipLocked,
            DbCapabilities.SkipLockedSyntax expectedSyntax,
            DbCapabilities.DbMaturity expectedMaturity) {

        DbCapabilities capabilities = DbCapabilityProbe.evaluateCapabilities(productName, majorVersion, minorVersion);

        assertNotNull(capabilities);
        assertEquals(expectedSkipLocked, capabilities.supportsSkipLocked());
        assertEquals(expectedSyntax, capabilities.skipLockedSyntax());
        assertEquals(expectedMaturity, capabilities.maturity());
    }

    @Test
    @DisplayName("Null product name defaults safely to UNSUPPORTED")
    void testNullProductNameDefaultsToUnsupported() {
        DbCapabilities capabilities = DbCapabilityProbe.evaluateCapabilities(null, 0, 0);

        assertNotNull(capabilities);
        assertFalse(capabilities.supportsSkipLocked());
        assertEquals(DbCapabilities.SkipLockedSyntax.NONE, capabilities.skipLockedSyntax());
        assertEquals(DbCapabilities.DbMaturity.UNSUPPORTED, capabilities.maturity());
    }

    @Test
    @DisplayName("Executable probe marks database UNSUPPORTED and fails strategy resolution when SQL throws SQLException")
    void testExecutableProbeFailsStartupOnSqlException() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement ps = mock(PreparedStatement.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(meta.getDatabaseMajorVersion()).thenReturn(16);
        when(meta.getDatabaseMinorVersion()).thenReturn(2);
        when(conn.getAutoCommit()).thenReturn(true);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenThrow(new SQLException("SKIP LOCKED not supported", "42000"));

        ReservationProperties props = new ReservationProperties();
        ReservationUnitLockDao dao = new ReservationUnitLockDao(null, new QueryDialectFactory());
        DbCapabilityProbe probe = new DbCapabilityProbe(ds, dao, props);

        DbCapabilities caps = probe.probeCapabilities();

        assertFalse(caps.supportsSkipLocked());
        assertEquals(DbCapabilities.SkipLockedSyntax.NONE, caps.skipLockedSyntax());
        assertEquals(DbCapabilities.DbMaturity.UNSUPPORTED, caps.maturity());
        assertEquals("failed", caps.probeResult());
        assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(caps));

        verify(conn).setAutoCommit(false);
        verify(conn).rollback();
        verify(conn).setAutoCommit(true);
    }

    @Test
    @DisplayName("Executable probe succeeds in rolled-back transaction and caches result")
    void testExecutableProbeSucceedsAndCaches() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(meta.getDatabaseMajorVersion()).thenReturn(16);
        when(meta.getDatabaseMinorVersion()).thenReturn(0);
        when(conn.getAutoCommit()).thenReturn(true);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(false);

        ReservationProperties props = new ReservationProperties();
        ReservationUnitLockDao dao = new ReservationUnitLockDao(null, new QueryDialectFactory());
        DbCapabilityProbe probe = new DbCapabilityProbe(ds, dao, props);

        DbCapabilities first = probe.probeCapabilities();
        DbCapabilities second = probe.probeCapabilities();

        assertSame(first, second);
        assertTrue(first.supportsSkipLocked());
        assertEquals("executed", first.probeResult());
        assertEquals("UNIT_POOL_SKIP_LOCKED", props.resolveEffectiveStrategy(first));

        verify(ds, times(1)).getConnection();
        verify(ps).setString(1, ReservationUnitLockDao.PROBE_SKU);
        verify(ps).setInt(2, 1);
        verify(conn).rollback();
    }

    @Test
    @DisplayName("Probe mode 'metadata' skips SQL execution")
    void testMetadataProbeEscapeHatchSkipsSql() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(meta.getDatabaseMajorVersion()).thenReturn(16);
        when(meta.getDatabaseMinorVersion()).thenReturn(0);

        ReservationProperties props = new ReservationProperties();
        props.setProbe("metadata");
        DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);

        DbCapabilities caps = probe.probeCapabilities();

        assertTrue(caps.supportsSkipLocked());
        assertEquals("metadata", caps.probeResult());
        verify(conn, never()).prepareStatement(anyString());
    }

    @Test
    @DisplayName("DbCapabilityInitializer fails startup under AUTO when probe fails or DB version is too old")
    void testInitializerFailsWhenProbeFailsUnderAuto() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement ps = mock(PreparedStatement.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(meta.getDatabaseMajorVersion()).thenReturn(16);
        when(meta.getDatabaseMinorVersion()).thenReturn(0);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenThrow(new SQLException("Simulated SQL probe failure", "42000"));

        ReservationProperties props = new ReservationProperties();
        props.setStrategy("AUTO");

        DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);
        DbCapabilityInitializer initializer = new DbCapabilityInitializer(probe, props);

        IllegalStateException ex = assertThrows(IllegalStateException.class, initializer::run);
        assertTrue(ex.getMessage().contains("does not support strict SKIP LOCKED reservations"));
    }

    @Test
    @DisplayName("DbCapabilityInitializer rejects H2 test-only database when prod profile is active")
    void testInitializerRejectsTestOnlyDbInProdProfile() throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement ps = mock(PreparedStatement.class);
        ResultSet rs = mock(ResultSet.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn("H2");
        when(meta.getDatabaseMajorVersion()).thenReturn(2);
        when(meta.getDatabaseMinorVersion()).thenReturn(3);
        when(conn.getAutoCommit()).thenReturn(true);
        when(conn.prepareStatement(anyString())).thenReturn(ps);
        when(ps.executeQuery()).thenReturn(rs);
        when(rs.next()).thenReturn(false);

        ReservationProperties props = new ReservationProperties();
        DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);
        MockEnvironment prodEnv = new MockEnvironment().withProperty("spring.profiles.active", "prod");
        prodEnv.setActiveProfiles("prod");
        DbCapabilityInitializer initializer = new DbCapabilityInitializer(probe, props, prodEnv);

        IllegalStateException ex = assertThrows(IllegalStateException.class, initializer::run);
        assertTrue(ex.getMessage().contains("Refusing to start in 'prod' profile on test-only database"));
    }

    @Test
    @DisplayName("MySQL and MariaDB fail capability gate when a non-InnoDB table exists")
    void testMysqlAndMariaDbRejectNonInnoDbTables() throws Exception {
        for (String product : new String[]{"MySQL", "MariaDB"}) {
            DataSource ds = mock(DataSource.class);
            Connection conn = mock(Connection.class);
            DatabaseMetaData meta = mock(DatabaseMetaData.class);
            PreparedStatement probePs = mock(PreparedStatement.class);
            ResultSet probeRs = mock(ResultSet.class);
            PreparedStatement enginePs = mock(PreparedStatement.class);
            ResultSet engineRs = mock(ResultSet.class);

            when(ds.getConnection()).thenReturn(conn);
            when(conn.getMetaData()).thenReturn(meta);
            when(meta.getDatabaseProductName()).thenReturn(product);
            when(meta.getDatabaseMajorVersion()).thenReturn(11);
            when(meta.getDatabaseMinorVersion()).thenReturn(2);
            when(conn.getAutoCommit()).thenReturn(true);

            when(conn.prepareStatement(contains("inventory_reservation_units"))).thenReturn(probePs);
            when(probePs.executeQuery()).thenReturn(probeRs);
            when(probeRs.next()).thenReturn(false);

            when(conn.prepareStatement(contains("information_schema.tables"))).thenReturn(enginePs);
            when(enginePs.executeQuery()).thenReturn(engineRs);
            when(engineRs.next()).thenReturn(true, false);
            when(engineRs.getString(1)).thenReturn("inventory_reservation_units");
            when(engineRs.getString(2)).thenReturn("MyISAM");

            ReservationProperties props = new ReservationProperties();
            DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);

            DbCapabilities caps = probe.probeCapabilities();
            assertFalse(caps.supportsSkipLocked());
            assertEquals("failed", caps.probeResult());
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(caps));
            assertTrue(ex.getMessage().contains("InnoDB engine check"));
            assertTrue(ex.getMessage().contains("inventory_reservation_units"));
            assertTrue(ex.getMessage().contains("docs/DATABASE_SUPPORT.md"));
        }
    }

    @Test
    @DisplayName("MySQL fails capability gate when @@binlog_format is STATEMENT and passes with ROW")
    void testMysqlBinlogFormatCheck() throws Exception {
        for (String format : new String[]{"STATEMENT", "ROW"}) {
            DataSource ds = mock(DataSource.class);
            Connection conn = mock(Connection.class);
            DatabaseMetaData meta = mock(DatabaseMetaData.class);
            PreparedStatement probePs = mock(PreparedStatement.class);
            ResultSet probeRs = mock(ResultSet.class);
            PreparedStatement enginePs = mock(PreparedStatement.class);
            ResultSet engineRs = mock(ResultSet.class);
            PreparedStatement binlogPs = mock(PreparedStatement.class);
            ResultSet binlogRs = mock(ResultSet.class);

            when(ds.getConnection()).thenReturn(conn);
            when(conn.getMetaData()).thenReturn(meta);
            when(meta.getDatabaseProductName()).thenReturn("MySQL");
            when(meta.getDatabaseMajorVersion()).thenReturn(8);
            when(meta.getDatabaseMinorVersion()).thenReturn(4);
            when(conn.getAutoCommit()).thenReturn(true);

            when(conn.prepareStatement(contains("inventory_reservation_units"))).thenReturn(probePs);
            when(probePs.executeQuery()).thenReturn(probeRs);
            when(probeRs.next()).thenReturn(false);

            when(conn.prepareStatement(contains("information_schema.tables"))).thenReturn(enginePs);
            when(enginePs.executeQuery()).thenReturn(engineRs);
            when(engineRs.next()).thenReturn(false);

            when(conn.prepareStatement(contains("@@binlog_format"))).thenReturn(binlogPs);
            when(binlogPs.executeQuery()).thenReturn(binlogRs);
            when(binlogRs.next()).thenReturn(true);
            when(binlogRs.getString(1)).thenReturn(format);

            ReservationProperties props = new ReservationProperties();
            DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);
            DbCapabilities caps = probe.probeCapabilities();

            if ("STATEMENT".equals(format)) {
                assertFalse(caps.supportsSkipLocked());
                assertEquals("failed", caps.probeResult());
                IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(caps));
                assertTrue(ex.getMessage().contains("binlog_format"));
                assertTrue(ex.getMessage().contains("STATEMENT"));
                assertTrue(ex.getMessage().contains("docs/DATABASE_SUPPORT.md"));
            } else {
                assertTrue(caps.supportsSkipLocked());
                assertEquals("executed", caps.probeResult());
                assertEquals("UNIT_POOL_SKIP_LOCKED", props.resolveEffectiveStrategy(caps));
            }
        }
    }

    @Test
    @DisplayName("SQL Server and IBM Db2 fail capability gate on unsupported isolation levels and pass on allowed levels")
    void testMssqlAndDb2IsolationLevelChecks() throws Exception {
        assertIsolationCheck("Microsoft SQL Server", 16, 0, Connection.TRANSACTION_SERIALIZABLE, false, "isolation level");
        assertIsolationCheck("Microsoft SQL Server", 16, 0, Connection.TRANSACTION_READ_UNCOMMITTED, false, "isolation level");
        assertIsolationCheck("Microsoft SQL Server", 16, 0, Connection.TRANSACTION_READ_COMMITTED, true, null);

        assertIsolationCheck("IBM DB2", 11, 5, Connection.TRANSACTION_SERIALIZABLE, false, "isolation level");
        assertIsolationCheck("IBM DB2", 11, 5, Connection.TRANSACTION_READ_UNCOMMITTED, false, "isolation level");
        assertIsolationCheck("IBM DB2", 11, 5, Connection.TRANSACTION_REPEATABLE_READ, true, null);
    }

    private void assertIsolationCheck(
            String productName,
            int major,
            int minor,
            int isolationLevel,
            boolean expectedPass,
            String expectedFailureSnippet
    ) throws Exception {
        DataSource ds = mock(DataSource.class);
        Connection conn = mock(Connection.class);
        DatabaseMetaData meta = mock(DatabaseMetaData.class);
        PreparedStatement probePs = mock(PreparedStatement.class);
        ResultSet probeRs = mock(ResultSet.class);

        when(ds.getConnection()).thenReturn(conn);
        when(conn.getMetaData()).thenReturn(meta);
        when(meta.getDatabaseProductName()).thenReturn(productName);
        when(meta.getDatabaseMajorVersion()).thenReturn(major);
        when(meta.getDatabaseMinorVersion()).thenReturn(minor);
        when(conn.getAutoCommit()).thenReturn(true);
        when(conn.getTransactionIsolation()).thenReturn(isolationLevel);
        when(conn.prepareStatement(anyString())).thenReturn(probePs);
        when(probePs.executeQuery()).thenReturn(probeRs);
        when(probeRs.next()).thenReturn(false);

        ReservationProperties props = new ReservationProperties();
        DbCapabilityProbe probe = new DbCapabilityProbe(ds, new ReservationUnitLockDao(null, new QueryDialectFactory()), props);
        DbCapabilities caps = probe.probeCapabilities();

        if (expectedPass) {
            assertTrue(caps.supportsSkipLocked(), "Expected pass for " + productName + " isolation " + isolationLevel);
            assertEquals("executed", caps.probeResult());
        } else {
            assertFalse(caps.supportsSkipLocked(), "Expected fail for " + productName + " isolation " + isolationLevel);
            assertEquals("failed", caps.probeResult());
            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(caps));
            assertTrue(ex.getMessage().contains(expectedFailureSnippet));
            assertTrue(ex.getMessage().contains("docs/DATABASE_SUPPORT.md"));
        }
    }
}
