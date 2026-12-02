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

import com.querydsl.sql.SQLServer2012Templates;
import com.querydsl.sql.SQLTemplates;
import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.security.sqli.SqlSanitizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class SqlServerQueryDialect extends AbstractQueryDialect {

    @Autowired
    public SqlServerQueryDialect(@Autowired(required = false) JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }

    @Override
    public DatabaseType getDatabaseType() {
        return DatabaseType.MSSQL;
    }

    @Override
    public SQLTemplates getQueryDslTemplates() {
        return SQLServer2012Templates.builder().build();
    }

    @Override
    public String getPaginationClause(int limit, int offset) {
        int safeLimit = SqlSanitizer.validateLimit(limit);
        int safeOffset = SqlSanitizer.validateOffset(offset);
        return String.format(" OFFSET %d ROWS FETCH NEXT %d ROWS ONLY", safeOffset, safeLimit);
    }

    @Override
    public String getTopStockItemsQuery(int limit) {
        int safeLimit = SqlSanitizer.validateLimit(limit);
        return "SELECT TOP (" + safeLimit + ") sku, quantity, warehouse_location FROM inventory_items ORDER BY quantity DESC";
    }

    @Override
    public String getReservationLockQuery(String sku, int limit) {
        return "SELECT TOP (?) id, sku, status, reservation_id, reserved_at, expires_at, created_at, version FROM inventory_reservation_units WITH (UPDLOCK, READPAST, ROWLOCK) WHERE sku = ? AND status = 'AVAILABLE' ORDER BY id";
    }

    @Override
    public String getOutboxLockQuery(int limit) {
        return "SELECT TOP (?) id, aggregate_type, aggregate_id, event_type, payload, status, created_at, sent_at, retry_count FROM outbox_events WITH (UPDLOCK, READPAST, ROWLOCK) WHERE status = ? ORDER BY id";
    }

    @Override
    public String getBulkUpsertItemSql() {
        return "MERGE INTO inventory_items WITH (HOLDLOCK) AS target " +
                "USING (VALUES (?, ?, ?, ?)) AS source (sku, quantity, reorder_threshold, warehouse_location) " +
                "ON target.sku = source.sku " +
                "WHEN MATCHED THEN UPDATE SET " +
                "target.quantity = source.quantity, " +
                "target.reorder_threshold = source.reorder_threshold, " +
                "target.warehouse_location = source.warehouse_location, " +
                "target.updated_at = CURRENT_TIMESTAMP, " +
                "target.version = target.version + 1 " +
                "WHEN NOT MATCHED THEN INSERT (sku, quantity, reorder_threshold, warehouse_location, updated_at, version) " +
                "VALUES (source.sku, source.quantity, source.reorder_threshold, source.warehouse_location, CURRENT_TIMESTAMP, 0);";
    }
}
