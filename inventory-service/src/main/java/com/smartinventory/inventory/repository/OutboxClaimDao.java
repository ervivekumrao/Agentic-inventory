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
import com.smartinventory.inventory.model.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Collections;
import java.util.List;

@Repository
public class OutboxClaimDao {

    private static final Logger log = LoggerFactory.getLogger(OutboxClaimDao.class);

    private final JdbcTemplate jdbcTemplate;
    private final QueryDialectFactory dialectFactory;

    @Autowired
    public OutboxClaimDao(@Autowired(required = false) JdbcTemplate jdbcTemplate, QueryDialectFactory dialectFactory) {
        this.jdbcTemplate = jdbcTemplate;
        this.dialectFactory = dialectFactory;
    }

    private static final RowMapper<OutboxEvent> ROW_MAPPER = (rs, rowNum) -> {
        OutboxEvent event = new OutboxEvent();
        event.setId(rs.getLong("id"));
        event.setAggregateType(rs.getString("aggregate_type"));
        event.setAggregateId(rs.getString("aggregate_id"));
        event.setEventType(rs.getString("event_type"));
        event.setPayload(rs.getString("payload"));
        event.setStatus(rs.getString("status"));
        event.setCreatedAt(rs.getTimestamp("created_at") != null ? rs.getTimestamp("created_at").toInstant() : null);
        event.setSentAt(rs.getTimestamp("sent_at") != null ? rs.getTimestamp("sent_at").toInstant() : null);
        event.setRetryCount(rs.getInt("retry_count"));
        return event;
    };

    public List<OutboxEvent> lockPendingOutboxEvents(String status, int limit, DatabaseType dbType) {
        if (jdbcTemplate == null || status == null || limit <= 0) {
            return Collections.emptyList();
        }

        QueryDialect dialect = dialectFactory.getDialect(dbType);
        String sql = dialect.getOutboxLockQuery(limit);

        if (dbType == DatabaseType.MSSQL) {
            return jdbcTemplate.query(sql, ROW_MAPPER, limit, status);
        } else {
            return jdbcTemplate.query(sql, ROW_MAPPER, status, limit);
        }
    }
}
