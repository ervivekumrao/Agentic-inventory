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

import java.util.Collections;
import java.util.List;

@Repository
public class ReservationUnitLockDao {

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

        if (dbType == DatabaseType.MSSQL) {
            return jdbcTemplate.query(sql, ROW_MAPPER, limit, sku);
        } else if (dbType == DatabaseType.ORACLE) {
            return jdbcTemplate.query(sql, ROW_MAPPER, sku, limit);
        } else {
            return jdbcTemplate.query(sql, ROW_MAPPER, sku, limit);
        }
    }
}
