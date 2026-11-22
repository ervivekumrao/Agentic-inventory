<!--
  Copyright (c) 2026 Vivek Umrao.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      http://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

# Database Schemas & Kafka Event Messaging Guide

This document specifies the persistence schemas for the multi-database relational persistence layer (PostgreSQL, MySQL, Oracle, MSSQL, DB2) and MongoDB, alongside the Apache Kafka event-driven messaging architecture.

---

## 🐘 1. Relational Persistence Schema (`inventory-service`)

- **Default Database**: PostgreSQL 15 (`inventory`)
- **Supported Engines**: PostgreSQL, MySQL, Oracle, Microsoft SQL Server, IBM DB2
- **ORM / Persistence**: Hibernate JPA on Spring Data JPA, supplemented by Spring `JdbcTemplate` and QueryDSL SQL
- **Connection Pool**: HikariCP (Max pool size: 10, Idle timeout: 30s, Connection timeout: 20s)

### Table 1: `inventory_items`
Stores active stock items and warehouse locations.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT / IDENTITY | Unique surrogate identifier. |
| `sku` | `VARCHAR(255)` | UNIQUE INDEX, NOT NULL | Stock Keeping Unit code. |
| `quantity` | `INTEGER` | NOT NULL | Current physical stock count on hand. |
| `reorder_threshold` | `INTEGER` | NOT NULL | Stock level threshold triggering replenishment. |
| `warehouse_location` | `VARCHAR(255)` | NOT NULL | Facility storage location name. |
| `updated_at` | `TIMESTAMP` | NOT NULL | Last stock update timestamp. |

### Table 2: `stock_transactions`
Stores immutable audit log of all stock adjustments (In, Out, Initial Setup).

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT / IDENTITY | Unique transaction audit ID. |
| `sku` | `VARCHAR(255)` | NOT NULL | Target SKU code. |
| `quantity_change` | `INTEGER` | NOT NULL | Delta stock change (+ positive or - negative). |
| `transaction_type` | `VARCHAR(50)` | NOT NULL | `INITIAL`, `IN`, `OUT`, `ADJUSTMENT`. |
| `reference_id` | `VARCHAR(255)` | NULLABLE | Associated Purchase Order / Sales Order ID. |
| `timestamp` | `TIMESTAMP` | NOT NULL | Event timestamp. |

### Table 3: `users`
Stores system accounts for Role-Based Access Control (RBAC).

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique user identifier. |
| `username` | `VARCHAR(255)` | UNIQUE INDEX, NOT NULL | Login username. |
| `password` | `VARCHAR(255)` | NOT NULL | BCrypt encrypted password hash. |
| `enabled` | `BOOLEAN / SMALLINT` | NOT NULL | Account active status flag. |
| `created_at` | `TIMESTAMP` | NOT NULL | User registration timestamp. |
| `updated_at` | `TIMESTAMP` | NOT NULL | Last modification timestamp. |

### Table 4: `roles`
Stores distinct administrative and operational security roles.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique role identifier. |
| `name` | `VARCHAR(255)` | UNIQUE INDEX, NOT NULL | Role name (`ROLE_ADMIN`, `ROLE_MANAGER`, `ROLE_ENTRY_OPERATOR`, `ROLE_USER`). |
| `description` | `VARCHAR(255)` | NULLABLE | Human-readable role description. |

### Table 5: `permissions`
Stores fine-grained system action permissions.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique permission identifier. |
| `name` | `VARCHAR(255)` | UNIQUE INDEX, NOT NULL | Permission string (`READ_INVENTORY`, `WRITE_INVENTORY`, `ADJUST_STOCK`, etc.). |
| `description` | `VARCHAR(255)` | NULLABLE | Permission details. |

### Join Tables: `user_roles` and `role_permissions`
- `user_roles`: `user_id` (BIGINT, FK -> `users.id`), `role_id` (BIGINT, FK -> `roles.id`).
- `role_permissions`: `role_id` (BIGINT, FK -> `roles.id`), `permission_id` (BIGINT, FK -> `permissions.id`).

### Table 6: `suppliers` (V3 Migration)
Stores vendor supplier profiles and procurement lead times.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique supplier ID. |
| `code` | `VARCHAR(64)` | UNIQUE INDEX, NOT NULL | Supplier code identifier (e.g. `SUP-GLOBAL-01`). |
| `name` | `VARCHAR(128)` | NOT NULL | Supplier company name. |
| `contact_email` | `VARCHAR(128)` | NULLABLE | Contact email address. |
| `lead_time_days` | `INTEGER` | DEFAULT 7 | Replenishment lead time in days. |
| `active` | `BOOLEAN` | DEFAULT TRUE | Active supplier status flag. |
| `created_at` | `TIMESTAMP` | NOT NULL | Record creation timestamp. |

### Table 7: `locations` (V3 Migration)
Stores multi-facility storage locations and warehouses.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique location ID. |
| `code` | `VARCHAR(64)` | UNIQUE INDEX, NOT NULL | Facility location code (e.g. `WH-NORTH`). |
| `name` | `VARCHAR(128)` | NOT NULL | Facility display name. |
| `type` | `VARCHAR(64)` | DEFAULT 'WAREHOUSE' | Facility type (`WAREHOUSE`, `RETAIL_STORE`, `FULFILLMENT_CENTER`). |
| `capacity` | `INTEGER` | DEFAULT 10000 | Maximum storage unit capacity. |

### Table 8: `purchase_orders` (V3 Migration)
Stores replenishment purchase order headers and lifecycle state.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique purchase order ID. |
| `order_number` | `VARCHAR(64)` | UNIQUE INDEX, NOT NULL | Order reference number (e.g. `PO-2026-0001`). |
| `supplier_code` | `VARCHAR(64)` | NOT NULL | Vendor supplier code. |
| `status` | `VARCHAR(32)` | NOT NULL DEFAULT 'DRAFT' | Order state (`DRAFT`, `SUBMITTED`, `APPROVED`, `RECEIVED`, `CANCELLED`). |
| `created_at` | `TIMESTAMP` | NOT NULL | Order creation timestamp. |
| `expected_delivery_date` | `TIMESTAMP` | NULLABLE | Target delivery date. |

### Table 9: `purchase_order_items` (V3 Migration)
Stores line items associated with a purchase order.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGINT` | PRIMARY KEY, AUTO_INCREMENT | Unique line item ID. |
| `purchase_order_id` | `BIGINT` | FK -> `purchase_orders.id` ON DELETE CASCADE | Associated purchase order. |
| `sku` | `VARCHAR(64)` | NOT NULL | Target SKU code. |
| `ordered_quantity` | `INTEGER` | NOT NULL DEFAULT 1 | Quantity ordered. |
| `received_quantity` | `INTEGER` | NOT NULL DEFAULT 0 | Quantity received. |
| `unit_cost` | `DOUBLE PRECISION` | DEFAULT 0.0 | Unit procurement cost. |

### Table 10: `inventory_reservations` (V4 Migration)
Stores flash-sale stock reservations with TTL expiry and user ownership tracking.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `VARCHAR(64)` | PRIMARY KEY | Reservation UUID identifier. |
| `sku` | `VARCHAR(64)` | NOT NULL | Reserved SKU code. |
| `quantity` | `INTEGER` | NOT NULL | Number of units reserved. |
| `status` | `VARCHAR(32)` | NOT NULL | `PENDING_PAYMENT`, `CLAIMED`, `RELEASED`, `EXPIRED`. |
| `idempotency_key` | `VARCHAR(128)` | UNIQUE INDEX | Client idempotency key preventing duplicate reservations. |
| `reserved_by_user` | `VARCHAR(100)` | INDEX, NULLABLE | User account owning reservation. |
| `owner_service_id` | `VARCHAR(100)` | NULLABLE | Originating microservice / tenant ID. |
| `expires_at` | `TIMESTAMP` | NOT NULL | Expiry deadline timestamp. |
| `created_at` | `TIMESTAMP` | NOT NULL | Reservation creation timestamp. |

### Table 11: `user_feedback_vectors` (V5 Migration - pgvector)
Stores active learning feedback, user intent corrections, and 384-D vector embeddings.

| Column | SQL Type | Constraints | Description |
| :--- | :--- | :--- | :--- |
| `id` | `BIGSERIAL` | PRIMARY KEY | Unique feedback vector ID. |
| `original_query` | `TEXT` | NOT NULL | Original user query string. |
| `user_correction` | `TEXT` | NULLABLE | Text correction provided by operator. |
| `corrected_intent` | `VARCHAR(100)` | INDEX | Ground-truth intent classification label. |
| `sort_field` | `VARCHAR(64)` | NULLABLE | Headings / sort field preference. |
| `sort_order` | `VARCHAR(32)` | NULLABLE | Sort order direction (`ASC`, `DESC`). |
| `rating` | `VARCHAR(32)` | DEFAULT 'THUMBS_DOWN' | Operator rating (`THUMBS_UP`, `THUMBS_DOWN`). |
| `embedding` | `TEXT / vector` | NULLABLE | 384-dimensional dense vector embedding JSON string / vector. |
| `created_at` | `TIMESTAMP` | NOT NULL | Feedback creation timestamp. |

---

## 📜 2. Flyway Database Schema Migration Log

| Migration Script | Description | Added Entities / Modifications |
| :--- | :--- | :--- |
| **`V1__init_schema.sql`** | Core relational schema | `inventory_items`, `stock_transactions`, `users`, `roles`, `permissions`, join tables |
| **`V2__add_reservations_and_outbox.sql`** | Reservations & Outbox | `inventory_reservations`, `inventory_reservation_units`, `outbox_events` |
| **`V3__add_domain_expansion_tables.sql`** | Purchase orders & domain expansion | `suppliers`, `locations`, `purchase_orders`, `purchase_order_items`, `reorder_threshold` |
| **`V4__reservation_ownership.sql`** | Security & ownership authorization | `reserved_by_user`, `owner_service_id`, `reserved_at` |
| **`V5__pgvector_feedback.sql`** | pgvector active learning feedback | `user_feedback_vectors` table and indexes |

`inventory-service` supports 5 relational database engines via the [`QueryDialect`](file:///home/user/work/Agentic-inventory/inventory-service/src/main/java/com/smartinventory/inventory/db/dialect/QueryDialect.java) polymorphic framework:

### Dialect Pagination Syntax Variations
| Database Engine | Dialect Implementation | Pagination Syntax | Driver & Notes |
| :--- | :--- | :--- | :--- |
| **PostgreSQL** | `PostgresQueryDialect` | `LIMIT {limit} OFFSET {offset}` | `org.postgresql:postgresql` |
| **MySQL** | `MySqlQueryDialect` | `LIMIT {offset}, {limit}` | `com.mysql:mysql-connector-j` |
| **Oracle** | `OracleQueryDialect` | `OFFSET {offset} ROWS FETCH NEXT {limit} ROWS ONLY` | `com.oracle.database.jdbc:ojdbc11` |
| **Microsoft SQL Server** | `SqlServerQueryDialect` | `ORDER BY id OFFSET {offset} ROWS FETCH NEXT {limit} ROWS ONLY` | `com.microsoft.sqlserver:mssql-jdbc` |
| **IBM DB2** | `Db2QueryDialect` | `OFFSET {offset} ROWS FETCH FIRST {limit} ROWS ONLY` | `com.ibm.db2:jcc` |

---

## 🍃 3. MongoDB Document Schema (`catalog-service`)

- **Database**: `catalog`
- **Collection**: `products`
- **Spring Data Mongo Repository**: [`ProductRepository.java`](file:///home/user/work/Agentic-inventory/catalog-service/src/main/java/com/smartinventory/catalog/repository/ProductRepository.java)

### Sample Document Structure:
```json
{
  "_id": {"$oid": "65a000000000000000000001"},
  "sku": "LAPTOP-PRO-15",
  "name": "Pro 15-inch Laptop",
  "description": "High-performance laptop with 16GB RAM and 512GB SSD",
  "category": "Electronics",
  "price": 1299.99,
  "attributes": {
    "brand": "SmartBrand",
    "warranty": "1 Year",
    "ram": "16GB",
    "storage": "512GB SSD"
  },
  "createdAt": {"$date": "2025-01-15T10:00:00.000Z"},
  "updatedAt": {"$date": "2025-01-15T10:00:00.000Z"}
}
```

### Collection Indexes:
- `_id`: Default MongoDB ObjectID index.
- `sku`: Unique sparse index enforcing SKU uniqueness across the catalog.
- `category`: B-Tree index accelerating category filtering queries.

---

## 📡 4. Apache Kafka Event Streaming Specifications

- **Broker**: `localhost:9092` (Container service `kafka:9092`)
- **Topic Name**: `inventory-stock-events`
- **Partitions**: Configured with partition key = `sku` to guarantee FIFO ordering per SKU.
- **Producer Class**: [`KafkaProducerService.java`](file:///home/user/work/Agentic-inventory/inventory-service/src/main/java/com/smartinventory/inventory/kafka/KafkaProducerService.java) in `inventory-service``.

### Event Payload Schema (`StockUpdateEvent`):
```json
{
  "sku": "LAPTOP-PRO-15",
  "quantity": 50,
  "eventType": "IN",
  "timestamp": "2025-01-15T10:30:00Z"
}
```

### Event Lifecycle:
1. Client submits stock change (`POST /api/inventory/{sku}/adjust` or `POST /api/inventory`).
2. `InventoryService` persists stock delta and records immutable `StockTransaction`.
3. `KafkaProducerService` formats and publishes `StockUpdateEvent` to Kafka asynchronously.
4. Downstream analytical services or forecasting pipelines consume events to recalibrate predictive demand models in real time.

---

## 🛠️ 5. Standalone Database Migration & Data Seeding Tool

Database migration (Flyway DDL) and initial reference data seeding are decoupled into a standalone tool that can be executed independently from a external configuration file (`config/seeder-migration.properties`) or environment variables:

- **Class**: [`MigrationSeederTool.java`](file:///H:/GitHubProjects/AgenticInventory/inventory-service/src/main/java/com/smartinventory/inventory/tool/MigrationSeederTool.java)
- **Config File**: [`config/seeder-migration.properties`](file:///H:/GitHubProjects/AgenticInventory/config/seeder-migration.properties)
- **Runner Scripts**: [`scripts/run_migration_seeder.sh`](file:///H:/GitHubProjects/AgenticInventory/scripts/run_migration_seeder.sh) & [`scripts/run_migration_seeder.bat`](file:///H:/GitHubProjects/AgenticInventory/scripts/run_migration_seeder.bat)

### Execution Modes (`--mode`):
- `migrate`: Runs Flyway schema DDL migrations against the target database.
- `seed`: Seeds security roles/users and executes JDBC bulk inventory reference data import.
- `all`: Sequentially runs migrations followed by data seeding.

### CLI Execution Example:
```bash
./gradlew :inventory-service:runMigrationSeeder --args="--config=config/seeder-migration.properties --mode=all"
```

---

## 📜 6. License & Copyright

```text
Copyright (c) 2026 Vivek Umrao.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```
