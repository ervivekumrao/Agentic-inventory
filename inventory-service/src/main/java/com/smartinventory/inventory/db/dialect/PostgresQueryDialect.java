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

import com.querydsl.core.Tuple;
import com.querydsl.core.types.dsl.Expressions;
import com.querydsl.core.types.dsl.NumberPath;
import com.querydsl.core.types.dsl.PathBuilder;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.sql.Configuration;
import com.querydsl.sql.PostgreSQLTemplates;
import com.querydsl.sql.SQLQuery;
import com.querydsl.sql.SQLTemplates;
import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.security.sqli.SqlSanitizer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
public class PostgresQueryDialect extends AbstractQueryDialect {

    @Autowired
    public PostgresQueryDialect(@Autowired(required = false) JdbcTemplate jdbcTemplate) {
        super(jdbcTemplate);
    }

    @Override
    public DatabaseType getDatabaseType() {
        return DatabaseType.POSTGRESQL;
    }

    @Override
    public SQLTemplates getQueryDslTemplates() {
        return PostgreSQLTemplates.builder().build();
    }

    @Override
    public String getPaginationClause(int limit, int offset) {
        SqlSanitizer.validateLimit(limit);
        SqlSanitizer.validateOffset(offset);
        return " LIMIT ? OFFSET ?";
    }

    @Override
    public Object[] getPaginationParameters(int limit, int offset) {
        return new Object[] { SqlSanitizer.validateLimit(limit), SqlSanitizer.validateOffset(offset) };
    }

    @Override
    public String getTopStockItemsQuery(int limit) {
        int safeLimit = SqlSanitizer.validateLimit(limit);
        Configuration configuration = new Configuration(getQueryDslTemplates());
        SQLQuery<Tuple> query = new SQLQuery<>(configuration);

        StringPath sku = Expressions.stringPath("sku");
        NumberPath<Integer> quantity = Expressions.numberPath(Integer.class, "quantity");
        StringPath warehouseLocation = Expressions.stringPath("warehouse_location");
        PathBuilder<Object> inventoryItems = new PathBuilder<>(Object.class, "inventory_items");

        return query.select(sku, quantity, warehouseLocation)
                .from(inventoryItems)
                .orderBy(quantity.desc())
                .limit(safeLimit)
                .getSQL().getSQL();
    }

    @Override
    public Object[] getTopStockItemsParameters(int limit) {
        return new Object[] { SqlSanitizer.validateLimit(limit) };
    }

    @Override
    public String getReservationLockQuery(String sku, int limit) {
        return "SELECT id, sku, status, reservation_id, reserved_at, expires_at, created_at, version FROM inventory_reservation_units WHERE sku = ? AND status = 'AVAILABLE' ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED";
    }

    @Override
    public String getOutboxLockQuery(int limit) {
        return "SELECT id, aggregate_type, aggregate_id, event_type, payload, status, created_at, sent_at, retry_count FROM outbox_events WHERE status = ? ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED";
    }

    @Override
    public String getBulkUpsertItemSql() {
        return "INSERT INTO inventory_items (sku, quantity, reorder_threshold, warehouse_location, updated_at, version) " +
                "VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, 0) " +
                "ON CONFLICT (sku) DO UPDATE SET " +
                "quantity = EXCLUDED.quantity, " +
                "reorder_threshold = EXCLUDED.reorder_threshold, " +
                "warehouse_location = EXCLUDED.warehouse_location, " +
                "updated_at = EXCLUDED.updated_at, " +
                "version = inventory_items.version + 1";
    }
}
