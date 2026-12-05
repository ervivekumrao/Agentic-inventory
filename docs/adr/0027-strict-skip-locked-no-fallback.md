# ADR 0027: Strict `SKIP LOCKED` Policy, Supported Database Matrix, and Fallback Retirement

## Status
Accepted

## Context
Earlier revisions ([ADR 0021](0021-portable-reservation-strategies.md)) paired `UNIT_POOL_SKIP_LOCKED` with a `COUNTER` fallback (`CounterReservationAllocator`) for databases lacking non-blocking row locks, and evaluated two alternative non-skip-locked candidates (`SHARDED_COUNTER` and `UNIT_POOL_OPTIMISTIC`).

Maintaining a separate non-skip-locked allocation path introduced dual state-machine invariants (`reserved_quantity` vs `inventory_reservation_units`), extra reconciliation branches, kill-switch operational drift, and inferior single-row lock contention under flash-sale traffic. Furthermore, all modern relational databases targeted by this platform natively support skip-locked semantics in currently maintained versions.

## Decision
1. **Strict `UNIT_POOL_SKIP_LOCKED` Only (No Fallback):**
   - `inventory.reservation.strategy` accepts only `AUTO` (default) or `UNIT_POOL_SKIP_LOCKED`.
   - `COUNTER`, `SHARDED_COUNTER`, and `UNIT_POOL_OPTIMISTIC` are rejected. `CounterReservationAllocator` and `inventory.reservation.kill-switch` are retired.
   - Configuring `COUNTER` or any unknown strategy throws `IllegalArgumentException` at startup (`ReservationProperties.resolveEffectiveStrategy`).

2. **Automatic SQL & Hibernate Dialect Resolution:**
   - `inventory.database.type` (`INVENTORY_DB_TYPE`) defaults to `AUTO`.
   - At startup, [`DbCapabilityProbe`](../../inventory-service/src/main/java/com/smartinventory/inventory/db/DbCapabilityProbe.java) inspects JDBC `DatabaseMetaData`, resolves the matching `DatabaseType` (`POSTGRESQL`, `MYSQL`, `MSSQL`, `ORACLE`, `DB2`), configures [`DatabaseQueryGenerator`](../../inventory-service/src/main/java/com/smartinventory/inventory/db/DatabaseQueryGenerator.java) / `QueryDialectFactory`, and selects the Hibernate 6.6 dialect in [`HibernateDialectCustomizerConfig`](../../inventory-service/src/main/java/com/smartinventory/inventory/config/HibernateDialectCustomizerConfig.java) (including `MariaDBDialect` when MariaDB is detected and `H2Dialect` for H2).
   - `DbCapabilityProbe` also executes a rolled-back skip-locked query against the live connection (`inventory.reservation.probe=execute`) to verify runtime engine support.

3. **Fail-Fast on Unsupported or Outdated Databases:**
   - If a database is below the minimum required version, is unknown, or fails the executable skip-locked probe, `DbCapabilityInitializer` fails startup immediately (`IllegalStateException`) and `CapabilityReadinessHealthIndicator` reports `DOWN`, instructing the operator to upgrade to a supported database version.
   - `H2` (`>= 2.2.220`) is classified as `DbMaturity.TEST_ONLY` for local tests and CI only; `DbCapabilityInitializer` and `CapabilityReadinessHealthIndicator` refuse `TEST_ONLY` databases when the `prod` Spring profile is active.

## Minimum Supported Database Matrix & Conditions
See [`docs/DATABASE_SUPPORT.md`](../DATABASE_SUPPORT.md) and [`SupportedDatabase.java`](../../inventory-service/src/main/java/com/smartinventory/inventory/db/SupportedDatabase.java) for the authoritative matrix of CI-tested versions, minimum accepted (untested floor) versions, engine conditions (InnoDB, MySQL `@@binlog_format`, SQL Server/Db2 isolation levels, Db2 conditional claim check), tiers, and driver packaging.

| Engine | Minimum Version | Tier | Skip-Locked Syntax | Required Conditions & Driver Notes |
| :--- | :---: | :---: | :--- | :--- |
| **PostgreSQL** | **12.0+** (14+ recommended) | `CERTIFIED` | `FOR UPDATE SKIP LOCKED` | Hibernate 6.6 & Flyway minimum is 12.0; versions `< 12.0` fail fast. Bundled driver (`org.postgresql:postgresql`). |
| **MySQL** | **8.0+** (8.4 LTS tested) | `CERTIFIED` | `FOR UPDATE SKIP LOCKED` | Skip-locked added in 8.0.1 and required by Hibernate 6.6; MySQL 5.7 fails fast; InnoDB required; `@@binlog_format` != `STATEMENT`. Bundled driver (`mysql-connector-j`). |
| **MariaDB** | **10.6+** (11 tested) | `CERTIFIED` | `FOR UPDATE SKIP LOCKED` | Skip-locked added in 10.6; InnoDB required. Uses `MariaDBDialect` in Hibernate and `MySqlQueryDialect` for QueryDSL/DAO. `< 10.6` fails fast. |
| **Microsoft SQL Server** | **2012 (11.0)+** (2016+/13.0+ recommended) | `SUPPORTED` | `WITH (UPDLOCK, READPAST, ROWLOCK)` | `OFFSET/FETCH` pagination and Hibernate 6.6 require 2012 (`11.0+`); isolation must be `READ_COMMITTED` or `REPEATABLE_READ`. `< 11.0` fails fast. Bundled driver (`mssql-jdbc`). |
| **Oracle Database** | **19c (19.0)+** (23 Free tested) | `EXPERIMENTAL` | Subquery `WHERE id IN (... FETCH FIRST) ... FOR UPDATE SKIP LOCKED` | Hibernate 6.6 & Flyway minimum is 19c. Bring-your-own `ojdbc11` driver; `< 19.0` fails fast. |
| **IBM Db2 LUW** | **11.5.4+** (`11.5` Mod Pack 4+) | `EXPERIMENTAL` | `WITH RS ... SKIP LOCKED DATA` | `SKIP LOCKED DATA` requires **11.5.4+ (Mod Pack 4)**, **row-organized tables**, CS/RS isolation, and conditional `AVAILABLE` claim verification. Bring-your-own `jcc` driver. |
| **H2** | **2.2.220+** (`2.3.232` bundled) | `TEST_ONLY` | `FOR UPDATE SKIP LOCKED` | Must run with `MODE=PostgreSQL` for tests. **Blocked in `prod` profile.** |

## Consequences
### Positive
- Eliminates dual allocation state machines, kill-switch complexity, and counter lock-serialization risk.
- Automatic SQL and Hibernate dialect detection removes manual `INVENTORY_DB_TYPE` configuration errors.
- Fail-fast version checks guarantee operators upgrade outdated engines rather than silently degrading flash-sale behaviour.

### Negative
- Legacy engines without `SKIP LOCKED` support (MySQL 5.7, MariaDB < 10.6, PostgreSQL < 12, SQL Server < 2012, Oracle < 19c, Db2 < 11.5.4 or column-organized Db2 tables) cannot run this application and must be upgraded before deployment.
