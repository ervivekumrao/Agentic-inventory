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

package com.smartinventory.inventory.repository;

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.dialect.QueryDialect;
import com.smartinventory.inventory.db.dialect.QueryDialectFactory;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.List;

@Repository
public class ReservationUnitLockDao {

    public static final String PROBE_SKU = "__capability_probe__";
    static final String CONDITIONAL_CLAIM_SQL =
            "UPDATE inventory_reservation_units "
                    + "SET status = 'RESERVED', reservation_id = ?, reserved_at = ?, expires_at = ?, version = version + 1 "
                    + "WHERE id = ? AND status = 'AVAILABLE'";

    private static final Logger log = LoggerFactory.getLogger(ReservationUnitLockDao.class);

    private final JdbcTemplate jdbcTemplate;
    private final QueryDialectFactory dialectFactory;

    @Autowired
    public ReservationUnitLockDao(@Autowired(required = false) JdbcTemplate jdbcTemplate, QueryDialectFactory dialectFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.dialectFactory = dialectFactory;
    }

    private static final RowMapper<InventoryReservationUnit> ROW_MAPPER = (rs, rowNum) -> {
        InventoryReservationUnit unit = new InventoryReservationUnit();
        unit.setId(rs.getLong("id"));
        unit.setSku(rs.getString("sku"));
        unit.setStatus(rs.getString("status"));
        unit.setReservationId(rs.getString("reservation_id"));
        unit.setReservedAt(rs.getTimestamp("reserved_at") != null ? rs.getTimestamp("reserved_at").toInstant() : null);
        unit.setExpiresAt(rs.getTimestamp("expires_at") != null ? rs.getTimestamp("expires_at").toInstant() : null);
        unit.setCreatedAt(rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null);
        unit.setVersion(rs.getLong("version"));
        return unit;
    };

    public List<InventoryReservationUnit> lockAvailableUnits(String sku, int limit, DatabaseType dbType) {
        if (jdbcTemplate == null || sku == null || limit <= 0) {
            return Collections.emptyList();
        }

        QueryDialect dialect = dialectFactory.getDialect(dbType);
        String sql = dialect.getReservationLockQuery(sku, limit);
        return jdbcTemplate.query(sql, ROW_MAPPER, resolveLockArgs(sku, limit, dbType));
    }

    /**
     * R4-7: Conditional claim confirmation for Db2 (IBM notes SKIP LOCKED DATA may not exclude
     * every locked/modified row). Verifies WHERE id = ? AND status = 'AVAILABLE' updated 1 row.
     */
    public boolean claimUnitIfAvailable(Long unitId, String reservationId, Instant reservedAt, Instant expiresAt) {
        if (jdbcTemplate == null || unitId == null) {
            return false;
        }
        int updated = jdbcTemplate.update(
                CONDITIONAL_CLAIM_SQL,
                reservationId,
                Timestamp.from(reservedAt),
                Timestamp.from(expiresAt),
                unitId
        );
        return updated == 1;
    }

    /**
     * Executes the dialect's real skip-locked query against the provided JDBC connection
     * for capability probing using a non-matching probe SKU so zero rows are locked.
     */
    public void executeProbeLockQuery(Connection conn, DatabaseType dbType) throws SQLException {
        QueryDialect dialect = dialectFactory.getDialect(dbType);
        String sql = dialect.getReservationLockQuery(PROBE_SKU, 1);
        Object[] args = resolveLockArgs(PROBE_SKU, 1, dbType);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            if (args[0] instanceof Integer limitArg) {
                ps.setInt(1, limitArg);
                ps.setString(2, (String) args[1]);
            } else {
                ps.setString(1, (String) args[0]);
                ps.setInt(2, (Integer) args[1]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                if (rs != null) {
                    rs.next();
                }
            }
        }
    }

    private Object[] resolveLockArgs(String sku, int limit, DatabaseType dbType) {
        if (dbType == DatabaseType.MSSQL) {
            return new Object[]{limit, sku};
        }
        return new Object[]{sku, limit};
    }
}
