# Database Support Matrix

Agentic Inventory strictly requires **skip-locked row claiming (`UNIT_POOL_SKIP_LOCKED`)** with **no non-skip-locked fallback** ([ADR 0027](adr/0027-strict-skip-locked-no-fallback.md)). At startup, `DbCapabilityProbe` detects the connected engine and version from JDBC metadata, automatically selects the SQL and Hibernate dialects (`INVENTORY_DB_TYPE=AUTO`), executes the real skip-locked query inside a rolled-back transaction, and verifies engine-specific conditions. Any database that fails version, probe, or condition checks refuses startup fast.

> **Important distinction:** **Tested version (CI)** is what our automated Docker/Testcontainers suite actually runs. **Minimum accepted (untested floor)** is the lowest version accepted by `DbCapabilityProbe` (`SupportedDatabase.java`) based on vendor feature introduction (`SKIP LOCKED` / `READPAST` / `SKIP LOCKED DATA`) and Hibernate 6.6 / Flyway requirements — these floors are **not** run in CI.

## Supported & Test-Only Engines

| Engine | Tested version (CI) | Minimum accepted (untested floor) | Conditions (checked by startup gate) | Tier | How verified (workflow & job) | Driver & licence |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **PostgreSQL** | 16 | 12.0 | `FOR UPDATE SKIP LOCKED` probe passes; Hibernate 6.6 & Flyway minimum `12.0` | `CERTIFIED` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Certified Database (postgresql)` on every PR/push | `org.postgresql:postgresql` (BSD-2-Clause, **bundled**) |
| **MySQL** | 8.4 LTS | 8.0 | `FOR UPDATE SKIP LOCKED` probe passes; all app tables must use `InnoDB` (`information_schema.tables`); `@@binlog_format` must not be `STATEMENT` (use `ROW` or `MIXED`) | `CERTIFIED` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Certified Database (mysql)` on every PR/push | `com.mysql:mysql-connector-j` (GPL v2 with FOSS exception, **bundled**) |
| **MariaDB** | 11 | 10.6 | `FOR UPDATE SKIP LOCKED` probe passes; all app tables must use `InnoDB` (non-InnoDB tables silently ignore `SKIP LOCKED`); uses Hibernate `MariaDBDialect` + `mysql/` migrations | `CERTIFIED` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Certified Database (mariadb)` on every PR/push | `org.mariadb.jdbc:mariadb-java-client` (LGPL v2.1, **BYO at runtime / Testcontainers in CI** — see [Connecting with MariaDB](#connecting-with-mariadb)) |
| **SQL Server** | 2022 | 2012 (11.0) | `WITH (UPDLOCK, READPAST, ROWLOCK)` probe passes; reservation isolation must be `READ_COMMITTED` or `REPEATABLE_READ` | `SUPPORTED` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Supported/Experimental Database (sqlserver)` (nightly / `workflow_dispatch`, must pass) | `com.microsoft.sqlserver:mssql-jdbc` (MIT, **bundled**) |
| **Oracle** | 23 Free | 19c (19.0) | Subquery + `FOR UPDATE SKIP LOCKED` probe passes | `EXPERIMENTAL` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Supported/Experimental Database (oracle)` (nightly / `workflow_dispatch`, `continue-on-error`) | `com.oracle.database.jdbc:ojdbc11` (Oracle Free Use Terms, **BYO `compileOnly`** — see [Adding a JDBC Driver](ADDING_JDBC_DRIVER.md)) |
| **IBM Db2** | 11.5 LUW | 11.5.4 | Row-organized tables only (`FOR UPDATE WITH RS ... SKIP LOCKED DATA`); CS (`READ_COMMITTED`) or RS (`REPEATABLE_READ`) isolation required; conditional `UPDATE ... WHERE id = ? AND status = 'AVAILABLE'` claim verification | `EXPERIMENTAL` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Supported/Experimental Database (db2)` (nightly / `workflow_dispatch`, `continue-on-error`) | `com.ibm.db2:jcc` (IBM licence agreement, **BYO `compileOnly`** — see [Adding a JDBC Driver](ADDING_JDBC_DRIVER.md)) |
| **H2** | 2.3.232 | 2.2.220 | `MODE=PostgreSQL` only; **refused when `spring.profiles.active` includes `prod`** | `TEST_ONLY` | `Agentic Inventory CI Pipeline` (`.github/workflows/ci.yml`) → `Build & Test (Java, Python & Web UI Microservices)` | `com.h2database:h2` (MPL 2.0 / EPL 1.0, `runtimeOnly` test/dev) |

## Compatible, Not Tested

| Family | Examples | Behaviour |
| :--- | :--- | :--- |
| PostgreSQL-compatible managed services | Amazon Aurora PostgreSQL, Google Cloud AlloyDB, Databricks Lakebase | They report PostgreSQL wire/JDBC metadata and will start **only if the `DbCapabilityProbe` version, `FOR UPDATE SKIP LOCKED` query, and schema checks pass**. No CI test coverage or SLA promise is made. |

## Connecting with MariaDB

The `Certified Database (mariadb)` CI job (`AbstractDatabaseIT`) runs `MariaDBContainer("mariadb:11")` using `org.mariadb.jdbc:mariadb-java-client` and a `jdbc:mariadb://...` URL. However, `mariadb-java-client` (LGPL v2.1) is declared in `integration-tests/build.gradle.kts` and is **not bundled** inside the `inventory-service` executable JAR or Docker image.

To connect `inventory-service` to MariaDB 10.6+ at runtime, use one of two options:

1. **Recommended (matches CI — bring-your-own `mariadb-java-client`):**
   - Mount `mariadb-java-client-<version>.jar` into `/app/drivers` (or pass `-Dloader.path=/path/to/drivers`; see [Adding a JDBC Driver](ADDING_JDBC_DRIVER.md)).
   - Set `SPRING_DATASOURCE_URL=jdbc:mariadb://<host>:3306/<database>` (leave `INVENTORY_DB_TYPE=AUTO`).
2. **Bundled driver fallback (`mysql-connector-j`):**
   - If you do not mount `mariadb-java-client`, you can use the bundled `com.mysql:mysql-connector-j` driver with `SPRING_DATASOURCE_URL=jdbc:mysql://<host>:3306/<database>` (leave `INVENTORY_DB_TYPE=AUTO`). Note that CI tests MariaDB with `mariadb-java-client`, not `mysql-connector-j`.

In both cases, `DbCapabilityProbe` inspects JDBC metadata (`"MariaDB"`), validates version `>= 10.6` and `InnoDB` storage engines on all base tables, and configures Hibernate `MariaDBDialect` alongside the `MYSQL` Flyway migration folder (`mysql/`).

## Not Supported

Startup fails fast (or is unsupported by architecture) for the following databases and configurations:

- **TiDB** — Distributed SQL dialect and pessimistic `SKIP LOCKED` semantics are untested and not supported.
- **SQLite** — Embedded single-writer file database without row-level `SKIP LOCKED`.
- **Databricks SQL warehouses and Delta tables** — Analytical warehouse / lakehouse engines without OLTP row-level `FOR UPDATE SKIP LOCKED`.
- **Google Cloud Spanner** — No `SKIP LOCKED` row-claiming clause documented for OLTP reservation pools.
- **MySQL before 8.0** (e.g., MySQL 5.7) — Lacks `FOR UPDATE SKIP LOCKED` and falls below Hibernate 6.6 minimum.
- **MariaDB before 10.6** (e.g., MariaDB 10.5) — Lacks `FOR UPDATE SKIP LOCKED`.
- **Non-InnoDB tables on MySQL / MariaDB** (e.g., `MyISAM`, `MEMORY`, `Aria`) — MariaDB/MySQL silently ignore or fail row locking on non-InnoDB tables; rejected at startup by `DbCapabilityProbe`.
- **MySQL with `@@binlog_format = STATEMENT`** — Unsafe for `SKIP LOCKED` under statement-based replication; rejected at startup by `DbCapabilityProbe` (use `ROW` or `MIXED`).
- **IBM Db2 BLU column-organized tables** or unsupported isolation levels (`READ_UNCOMMITTED` / `SERIALIZABLE` on SQL Server or Db2) — Rejected at startup.

## Keeping Code and Documentation Equal

[`SupportedDatabase.java`](../inventory-service/src/main/java/com/smartinventory/inventory/db/SupportedDatabase.java) is the single source of truth for engine names, CI-tested versions, minimum accepted versions, tiers, and conditions. `DbCapabilityProbe` reads its minimums directly from `SupportedDatabase`, and `SupportedDatabaseDocParityTest` fails `:inventory-service:test` if any enum entry's engine name, tested version, or minimum version is missing from this document.
