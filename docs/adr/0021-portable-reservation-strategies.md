# ADR 0021: Portable Reservation Strategies and Database Support Matrix

## Status
Accepted (updated by [ADR 0027](0027-non-skip-locked-fast-path-decision.md) — strict `SKIP LOCKED` required; `COUNTER` fallback retired)

## Context
The repository previously hard-coded PostgreSQL-specific `FOR UPDATE SKIP LOCKED` native queries in `InventoryReservationUnitRepository` and `OutboxEventRepository`, locking the application to PostgreSQL. To support multi-database deployments across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and IBM DB2, the reservation mechanism must adapt dynamically to each engine's skip-locked syntax and pagination/upsert dialect without compromising flash-sale concurrency.

## Decision
We implemented a dynamic, capability-verified reservation architecture:

1. **Strict Strategy Selection (`AUTO | UNIT_POOL_SKIP_LOCKED`)**:
   - At application startup, `DbCapabilityProbe` inspects database product/version metadata and executes a rolled-back skip-locked query against `ReservationUnitLockDao`.
   - `AUTO` (default) resolves the database dialect automatically (`DatabaseQueryGenerator`, `QueryDialectFactory`, `HibernateDialectCustomizerConfig`) and enables `UNIT_POOL_SKIP_LOCKED`.
   - Per [ADR 0027](0027-non-skip-locked-fast-path-decision.md), fallback `COUNTER` mode has been retired: databases below minimum supported versions or failing the executable skip-locked probe fail startup fast with explicit upgrade instructions.

2. **Allocation Header State (`allocation_strategy`)**:
   - Every reservation header record stores its `allocation_strategy` for auditability and safe handling of in-flight headers across upgrades.

3. **Vendor Support Tiers** (minimum versions in [ADR 0027](0027-non-skip-locked-fast-path-decision.md)):
   - **Certified**: PostgreSQL 12.0+ (14+ rec), MySQL 8.0+ (8.4 LTS tested), MariaDB 10.6+ (Full support, verified on CI Testcontainers).
   - **Supported**: SQL Server 2012 (11.0)+ (2016+ rec, 2022 tested on nightly CI).
   - **Experimental**: Oracle 19c+ (23 Free tested), IBM DB2 LUW 11.5.4+ (Mod Pack 4, row-organized tables).
   - **Test-Only**: H2 2.2.220+ (`TEST_ONLY`, blocked when `prod` profile is active).
   - **Unsupported**: Any older version or engine failing the probe fails startup fast.

4. **Fixed Locking Order**:
   To prevent deadlocks under high concurrency:
   Lock Units (`SKIP LOCKED` / `READPAST` / `SKIP LOCKED DATA`) -> Lock Reservation Header -> Lock Master Item Row.

## Consequences
### Positive
- **Database Engine Portability**: App runs automatically across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and DB2 using native skip-locked semantics.
- **Fail-Fast Safety**: Prevents silent misconfigurations, downgrade regressions, or test-only H2 usage in production.
- **Single Reservation Path**: Removes non-skip-locked lock contention and dual-mode edge cases.

### Negative
- **Minimum Engine Requirements**: Deployments on legacy database versions without `SKIP LOCKED` support must upgrade before running `inventory-service`.
