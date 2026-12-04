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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.SQLException;
import java.util.function.Supplier;

@Component
public class DbCapabilityProbe {

    private static final Logger log = LoggerFactory.getLogger(DbCapabilityProbe.class);

    public static final String SUPPORTED_ENGINES_SUMMARY =
            "PostgreSQL 12+ (14+ recommended), MySQL 8.0+, MariaDB 10.6+, " +
            "SQL Server 2012 (11.0)+, Oracle 19c+ (Experimental), IBM Db2 11.5.4+ (Experimental, row-organized tables), " +
            "H2 2.2.220+ (test-only)";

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
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed");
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
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed");
        }
    }

    private DbCapabilities doProbe() {
        if (dataSource == null) {
            return new DbCapabilities("Unknown", DatabaseType.POSTGRESQL, 0, 0, false,
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed");
        }

        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData metaData = conn.getMetaData();
            String productName = metaData.getDatabaseProductName();
            int majorVersion = metaData.getDatabaseMajorVersion();
            int minorVersion = metaData.getDatabaseMinorVersion();

            DbCapabilities metaCaps = evaluateCapabilities(productName, majorVersion, minorVersion);
            cachedMetadata = metaCaps;

            if (!metaCaps.supportsSkipLocked()) {
                log.error("Database {} {}.{} does not meet minimum supported version requirements for strict SKIP LOCKED locking. Supported engines: {}",
                        metaCaps.product(), metaCaps.majorVersion(), metaCaps.minorVersion(), SUPPORTED_ENGINES_SUMMARY);
                return new DbCapabilities(
                        metaCaps.product(),
                        metaCaps.dialectType(),
                        metaCaps.majorVersion(),
                        metaCaps.minorVersion(),
                        false,
                        DbCapabilities.SkipLockedSyntax.NONE,
                        DbCapabilities.DbMaturity.UNSUPPORTED,
                        "unsupported"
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
                    DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "failed");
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
            conn.rollback();

            return new DbCapabilities(
                    metaCaps.product(),
                    metaCaps.dialectType(),
                    metaCaps.majorVersion(),
                    metaCaps.minorVersion(),
                    metaCaps.supportsSkipLocked(),
                    metaCaps.skipLockedSyntax(),
                    metaCaps.maturity(),
                    "executed"
            );
        } catch (SQLException e) {
            try {
                conn.rollback();
            } catch (SQLException rollbackEx) {
                log.debug("Probe rollback ignored: {}", rollbackEx.getMessage());
            }
            log.error("Executable skip-locked capability probe failed for {} {}.{} (SQLState={}, error={}). " +
                            "Strict SKIP LOCKED locking is required; upgrade to a supported DB version ({}).",
                    metaCaps.product(), metaCaps.majorVersion(), metaCaps.minorVersion(),
                    e.getSQLState(), e.getMessage(), SUPPORTED_ENGINES_SUMMARY);
            return new DbCapabilities(
                    metaCaps.product(),
                    metaCaps.dialectType(),
                    metaCaps.majorVersion(),
                    metaCaps.minorVersion(),
                    false,
                    DbCapabilities.SkipLockedSyntax.NONE,
                    DbCapabilities.DbMaturity.UNSUPPORTED,
                    "failed"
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

    public static DbCapabilities evaluateCapabilities(String productName, int majorVersion, int minorVersion) {
        String pName = (productName != null) ? productName.toLowerCase() : "";

        if (pName.contains("postgres")) {
            boolean supported = majorVersion >= 12;
            return new DbCapabilities(
                    productName, DatabaseType.POSTGRESQL, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.CERTIFIED : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("mariadb")) {
            boolean supported = (majorVersion > 10) || (majorVersion == 10 && minorVersion >= 6);
            return new DbCapabilities(
                    productName, DatabaseType.MYSQL, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.CERTIFIED : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("mysql")) {
            boolean supported = majorVersion >= 8;
            return new DbCapabilities(
                    productName, DatabaseType.MYSQL, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.CERTIFIED : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("sql server") || pName.contains("microsoft")) {
            boolean supported = majorVersion >= 11;
            return new DbCapabilities(
                    productName, DatabaseType.MSSQL, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.READPAST : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.SUPPORTED : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("oracle")) {
            boolean supported = majorVersion >= 19;
            return new DbCapabilities(
                    productName, DatabaseType.ORACLE, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.EXPERIMENTAL : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("db2")) {
            boolean supported = (majorVersion > 11) || (majorVersion == 11 && minorVersion >= 5);
            return new DbCapabilities(
                    productName, DatabaseType.DB2, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.DB2_SKIP_LOCKED_DATA : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.EXPERIMENTAL : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        if (pName.contains("h2")) {
            boolean supported = (majorVersion > 2) || (majorVersion == 2 && minorVersion >= 2);
            return new DbCapabilities(
                    productName, DatabaseType.POSTGRESQL, majorVersion, minorVersion,
                    supported,
                    supported ? DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED : DbCapabilities.SkipLockedSyntax.NONE,
                    supported ? DbCapabilities.DbMaturity.TEST_ONLY : DbCapabilities.DbMaturity.UNSUPPORTED
            );
        }

        return new DbCapabilities(
                productName != null ? productName : "Unknown",
                DatabaseType.POSTGRESQL,
                majorVersion, minorVersion,
                false, DbCapabilities.SkipLockedSyntax.NONE,
                DbCapabilities.DbMaturity.UNSUPPORTED
        );
    }
}
