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
import com.smartinventory.inventory.service.reservation.UnitPoolSkipLockedAllocator;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.lang.reflect.Method;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

@Component
public class DbCapabilityProbe {

    private static final Logger log = LoggerFactory.getLogger(DbCapabilityProbe.class);

    public static final String SUPPORTED_ENGINES_SUMMARY =
            "PostgreSQL 12+ (14+ recommended), MySQL 8.0+, MariaDB 10.6+, " +
            "SQL Server 2012 (11.0)+, Oracle 19c+ (Experimental), IBM Db2 11.5.4+ (Experimental, row-organized tables), " +
            "H2 2.2.220+ (test-only)";

    private static final String NON_INNODB_TABLES_SQL =
            "SELECT table_name, engine FROM information_schema.tables " +
            "WHERE table_schema = DATABASE() AND table_type = 'BASE TABLE' " +
            "AND (engine IS NULL OR UPPER(engine) <> 'INNODB') ORDER BY table_name";

    private static final String MYSQL_BINLOG_FORMAT_SQL = "SELECT @@binlog_format";

    private final DataSource dataSource;
    private final Supplier<ReservationUnitLockDao> lockDaoSupplier;
    private final ReservationProperties reservationProperties;
    private volatile DbCapabilities cachedMetadata;
    private volatile DbCapabilities cachedCapabilities;

    @Autowired
    public DbCapabilityProbe(
            DataSource dataSource,
            ObjectProvider<ReservationUnitLockDao> lockDaoProvider,
            ReservationProperties reservationProperties
    ) {
        this.dataSource = dataSource;
        this.lockDaoSupplier = () -> lockDaoProvider != null
                ? lockDaoProvider.getIfAvailable(() -> new ReservationUnitLockDao(null, new QueryDialectFactory()))
                : new ReservationUnitLockDao(null, new QueryDialectFactory());
        this.reservationProperties = reservationProperties != null ? reservationProperties : new ReservationProperties();
    }

    public DbCapabilityProbe(
            DataSource dataSource,
            ReservationUnitLockDao lockDao,
            ReservationProperties reservationProperties
    ) {
        this.dataSource = dataSource;
        ReservationUnitLockDao resolved = lockDao != null ? lockDao : new ReservationUnitLockDao(null, new QueryDialectFactory());
        this.lockDaoSupplier = () -> resolved;
        this.reservationProperties = reservationProperties != null ? reservationProperties : new ReservationProperties();
    }

    public DbCapabilityProbe(DataSource dataSource) {
        this(dataSource, new ReservationUnitLockDao(null, new QueryDialectFactory()), new ReservationProperties());
    }

    /**
     * Metadata-only sniff safe to call before schema migrations or Hibernate DDL generation complete.
     */
    public DbCapabilities probeMetadata() {
        if (cachedMetadata != null) {
            return cachedMetadata;
        }
        synchronized (this) {
            if (cachedMetadata != null) {
                return cachedMetadata;
            }
            cachedMetadata = doMetadataProbe();
            return cachedMetadata;
        }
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

    private DbCapabilities doMetadataProbe() {
        if (dataSource == null) {
            return new DbCapabilities("Unknown", DatabaseType.POSTGRESQL, 0, 0, false,
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed",
                    "DataSource is not configured. See docs/DATABASE_SUPPORT.md.");
        }

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            String productName = metaData.getDatabaseProductName();
            int majorVersion = metaData.getDatabaseMajorVersion();
            int minorVersion = metaData.getDatabaseMinorVersion();

            return evaluateCapabilities(productName, majorVersion, minorVersion);
        } catch (SQLException e) {
            log.error("Failed to inspect DatabaseMetaData from DataSource (SQLState={}, error={}).",
                    e.getSQLState(), e.getMessage());
            return new DbCapabilities("Unknown", DatabaseType.POSTGRESQL, 0, 0, false,
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed",
                    "Failed to inspect DatabaseMetaData (" + e.getMessage() + "). See docs/DATABASE_SUPPORT.md.");
        }
    }

    private DbCapabilities doProbe() {
        if (dataSource == null) {
            return new DbCapabilities("Unknown", DatabaseType.POSTGRESQL, 0, 0, false,
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed",
                    "DataSource is not configured. See docs/DATABASE_SUPPORT.md.");
        }

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            String productName = metaData.getDatabaseProductName();
            int majorVersion = metaData.getDatabaseMajorVersion();
            int minorVersion = metaData.getDatabaseMinorVersion();

            DbCapabilities metaCaps = evaluateCapabilities(productName, majorVersion, minorVersion);
            cachedMetadata = metaCaps;

            if (!metaCaps.supportsSkipLocked()) {
                String msg = "Database " + metaCaps.product() + " " + metaCaps.majorVersion() + "." + metaCaps.minorVersion()
                        + " does not meet minimum supported version requirements for strict SKIP LOCKED locking. "
                        + "See docs/DATABASE_SUPPORT.md. Supported engines: " + SUPPORTED_ENGINES_SUMMARY;
                log.error(msg);
                return new DbCapabilities(
                        metaCaps.product(),
                        metaCaps.dialectType(),
                        metaCaps.majorVersion(),
                        metaCaps.minorVersion(),
                        false,
                        DbCapabilities.SkipLockedSyntax.NONE,
                        DbCapabilities.DbMaturity.UNSUPPORTED,
                        "unsupported",
                        msg
                );
            }

            if (!reservationProperties.isExecuteProbeEnabled()) {
                return metaCaps;
            }

            return executeSkipLockedProbe(conn, metaCaps);
        } catch (SQLException e) {
            log.error("Failed to inspect DatabaseMetaData from DataSource (SQLState={}, error={}).",
                    e.getSQLState(), e.getMessage());
            return new DbCapabilities("Unknown", DatabaseType.POSTGRESQL, 0, 0, false,
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed",
                    "Failed to inspect DatabaseMetaData (" + e.getMessage() + "). See docs/DATABASE_SUPPORT.md.");
        }
    }

    private DbCapabilities executeSkipLockedProbe(Connection conn, DbCapabilities metaCaps) {
        boolean originalAutoCommit = false;
        boolean autoCommitRead = false;
        try {
            originalAutoCommit = conn.getAutoCommit();
            autoCommitRead = true;
            if (originalAutoCommit) {
                conn.setAutoCommit(false);
            }
            lockDaoSupplier.get().executeProbeLockQuery(conn, metaCaps.dialectType());

            String conditionFailure = checkEngineConditions(conn, metaCaps);
            if (conditionFailure != null) {
                conn.rollback();
                log.error(conditionFailure);
                return new DbCapabilities(
                        metaCaps.product(),
                        metaCaps.dialectType(),
                        metaCaps.majorVersion(),
                        metaCaps.minorVersion(),
                        false,
                        DbCapabilities.SkipLockedSyntax.NONE,
                        DbCapabilities.DbMaturity.UNSUPPORTED,
                        "failed",
                        conditionFailure
                );
            }

            conn.rollback();

            return new DbCapabilities(
                    metaCaps.product(),
                    metaCaps.dialectType(),
                    metaCaps.majorVersion(),
                    metaCaps.minorVersion(),
                    metaCaps.supportsSkipLocked(),
                    metaCaps.skipLockedSyntax(),
                    metaCaps.maturity(),
                    "executed",
                    null
            );
        } catch (SQLException e) {
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                log.debug("Probe rollback ignored: {}", rollbackEx.getMessage());
            }
            String failureMsg = "Executable skip-locked capability probe failed for " + metaCaps.product() + " "
                    + metaCaps.majorVersion() + "." + metaCaps.minorVersion()
                    + " (SQLState=" + e.getSQLState() + ", error=" + e.getMessage() + "). "
                    + "Strict SKIP LOCKED locking is required; see docs/DATABASE_SUPPORT.md.";
            log.error(failureMsg);
            return new DbCapabilities(
                    metaCaps.product(),
                    metaCaps.dialectType(),
                    metaCaps.majorVersion(),
                    metaCaps.minorVersion(),
                    false,
                    DbCapabilities.SkipLockedSyntax.NONE,
                    DbCapabilities.DbMaturity.UNSUPPORTED,
                    "failed",
                    failureMsg
            );
        } finally {
            if (autoCommitRead && originalAutoCommit) {
                try {
                    conn.setAutoCommit(true);
                } catch (SQLException resetEx) {
                    log.debug("Failed to restore autoCommit after capability probe: {}", resetEx.getMessage());
                }
            }
        }
    }

    private String checkEngineConditions(Connection conn, DbCapabilities metaCaps) throws SQLException {
        if (metaCaps.dialectType() == DatabaseType.MYSQL) {
            List<String> nonInnoDbTables = findNonInnoDbTables(conn);
            if (!nonInnoDbTables.isEmpty()) {
                return "MySQL/MariaDB InnoDB engine check failed: non-InnoDB table(s) ["
                        + String.join(", ", nonInnoDbTables)
                        + "] detected; SKIP LOCKED requires InnoDB tables. See docs/DATABASE_SUPPORT.md.";
            }
            if (!isMariaDb(metaCaps.product())) {
                String binlogFormat = readMySqlBinlogFormat(conn);
                if ("STATEMENT".equalsIgnoreCase(binlogFormat)) {
                    return "MySQL binlog_format check failed: @@binlog_format is 'STATEMENT', "
                            + "which is unsafe with SKIP LOCKED; configure binlog_format=ROW or MIXED. See docs/DATABASE_SUPPORT.md.";
                }
            }
        }

        if (metaCaps.dialectType() == DatabaseType.MSSQL || metaCaps.dialectType() == DatabaseType.DB2) {
            String isolationFailure = checkReservationIsolationLevel(conn, metaCaps.dialectType());
            if (isolationFailure != null) {
                return isolationFailure;
            }
        }
        return null;
    }

    private List<String> findNonInnoDbTables(Connection conn) throws SQLException {
        List<String> nonInnoDb = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(NON_INNODB_TABLES_SQL);
             ResultSet rs = ps.executeQuery()) {
            while (rs != null && rs.next()) {
                String tableName = rs.getString(1);
                String engine = rs.getString(2);
                nonInnoDb.add(tableName + " (" + (engine != null ? engine : "unknown") + ")");
            }
        }
        return nonInnoDb;
    }

    private String readMySqlBinlogFormat(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(MYSQL_BINLOG_FORMAT_SQL);
             ResultSet rs = ps.executeQuery()) {
            if (rs != null && rs.next()) {
                String val = rs.getString(1);
                return val != null ? val.trim() : null;
            }
        }
        return null;
    }

    private String checkReservationIsolationLevel(Connection conn, DatabaseType dbType) throws SQLException {
        Isolation declared = resolveAllocatorDeclaredIsolation();
        if (declared == Isolation.SERIALIZABLE || declared == Isolation.READ_UNCOMMITTED) {
            return formatIsolationFailure(dbType, "declared @Transactional isolation " + declared.name());
        }

        int txIsolation = conn.getTransactionIsolation();
        if (txIsolation != Connection.TRANSACTION_READ_COMMITTED
                && txIsolation != Connection.TRANSACTION_REPEATABLE_READ) {
            return formatIsolationFailure(dbType, "connection isolation " + describeJdbcIsolation(txIsolation));
        }
        return null;
    }

    private Isolation resolveAllocatorDeclaredIsolation() {
        try {
            Method allocateMethod = UnitPoolSkipLockedAllocator.class.getMethod(
                    "allocate", String.class, int.class, String.class, Instant.class, String.class);
            Transactional tx = allocateMethod.getAnnotation(Transactional.class);
            return tx != null ? tx.isolation() : Isolation.DEFAULT;
        } catch (NoSuchMethodException e) {
            return Isolation.DEFAULT;
        }
    }

    private String formatIsolationFailure(DatabaseType dbType, String observed) {
        if (dbType == DatabaseType.MSSQL) {
            return "SQL Server isolation level check failed: READPAST requires READ_COMMITTED or REPEATABLE_READ, "
                    + "but observed " + observed + ". See docs/DATABASE_SUPPORT.md.";
        }
        return "IBM Db2 isolation level check failed: SKIP LOCKED DATA requires CS (READ_COMMITTED) or RS (REPEATABLE_READ), "
                + "but observed " + observed + ". See docs/DATABASE_SUPPORT.md.";
    }

    private static String describeJdbcIsolation(int isolation) {
        return switch (isolation) {
            case Connection.TRANSACTION_NONE -> "TRANSACTION_NONE (0)";
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "TRANSACTION_READ_UNCOMMITTED (1)";
            case Connection.TRANSACTION_READ_COMMITTED -> "TRANSACTION_READ_COMMITTED (2)";
            case Connection.TRANSACTION_REPEATABLE_READ -> "TRANSACTION_REPEATABLE_READ (4)";
            case Connection.TRANSACTION_SERIALIZABLE -> "TRANSACTION_SERIALIZABLE (8)";
            default -> "CUSTOM (" + isolation + ")";
        };
    }

    private static boolean isMariaDb(String productName) {
        return productName != null && productName.toLowerCase().contains("mariadb");
    }

    public static DbCapabilities evaluateCapabilities(String productName, int majorVersion, int minorVersion) {
        String pName = (productName != null) ? productName.toLowerCase() : "";

        if (pName.contains("postgres")) {
            return fromSupportedDatabase(SupportedDatabase.POSTGRESQL, productName, majorVersion, minorVersion);
        }
        if (pName.contains("mariadb")) {
            return fromSupportedDatabase(SupportedDatabase.MARIADB, productName, majorVersion, minorVersion);
        }
        if (pName.contains("mysql")) {
            return fromSupportedDatabase(SupportedDatabase.MYSQL, productName, majorVersion, minorVersion);
        }
        if (pName.contains("sql server") || pName.contains("microsoft")) {
            return fromSupportedDatabase(SupportedDatabase.MSSQL, productName, majorVersion, minorVersion);
        }
        if (pName.contains("oracle")) {
            return fromSupportedDatabase(SupportedDatabase.ORACLE, productName, majorVersion, minorVersion);
        }
        if (pName.contains("db2")) {
            return fromSupportedDatabase(SupportedDatabase.DB2, productName, majorVersion, minorVersion);
        }
        if (pName.contains("h2")) {
            return fromSupportedDatabase(SupportedDatabase.H2, productName, majorVersion, minorVersion);
        }

        return new DbCapabilities(
                productName != null ? productName : "Unknown",
                DatabaseType.POSTGRESQL,
                majorVersion, minorVersion,
                false, DbCapabilities.SkipLockedSyntax.NONE,
                DbCapabilities.DbMaturity.UNSUPPORTED
        );
    }

    private static DbCapabilities fromSupportedDatabase(
            SupportedDatabase spec,
            String productName,
            int majorVersion,
            int minorVersion
    ) {
        boolean supported = spec.supportsVersion(majorVersion, minorVersion);
        return new DbCapabilities(
                productName,
                spec.getDialectType(),
                majorVersion,
                minorVersion,
                supported,
                supported ? spec.getSkipLockedSyntax() : DbCapabilities.SkipLockedSyntax.NONE,
                supported ? spec.getTier() : DbCapabilities.DbMaturity.UNSUPPORTED
        );
    }
}
