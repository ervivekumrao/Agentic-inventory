# ADR 0021: Portable Reservation Strategies and Database Support Matrix

## Status
Accepted

## Context
The repository previously hard-coded PostgreSQL-specific `FOR UPDATE SKIP LOCKED` native queries in `InventoryReservationUnitRepository` and `OutboxEventRepository`, locking the application to PostgreSQL. To support multi-database deployments across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and IBM DB2, the reservation mechanism must adapt dynamically to database engine capabilities without sacrificing flash-sale throughput where supported, while providing a correct fallback (basic mode) elsewhere.

## Decision
We implemented a dynamic, capability-based reservation allocation architecture:

1. **Strategy Selection (`AUTO | UNIT_POOL_SKIP_LOCKED | COUNTER`)**:
   - At application startup, `DbCapabilityProbe` inspects the database product and major version via JDBC metadata (bypassing Hibernate metadata access limits).
   - If the database capability probe confirms skip-locked support (`FOR UPDATE SKIP LOCKED`, `READPAST`, or DB2 `SKIP LOCKED DATA`), `UNIT_POOL_SKIP_LOCKED` strategy is selected.
   - If skip-locked is unsupported or disabled (e.g. MySQL 5.7, MariaDB <10.6, H2), `COUNTER` strategy (basic mode) is selected.
   - An explicit strategy configuration (`inventory.reservation.strategy`) that requires capabilities absent in the database fails startup fast with a clear error.

2. **Allocation Header State (`allocation_strategy`)**:
   - Every reservation header record stores its `allocation_strategy`. Release, claim, and TTL expiry operations dispatch according to the header's recorded strategy, ensuring rolling deploys and configuration updates never strand in-flight reservations.

3. **Vendor Support Tiers**:
   - **Certified**: PostgreSQL 14+, MySQL 8.4+, MariaDB 10.6+ (Full support, verified on CI Testcontainers).
   - **Supported**: SQL Server 2022 (Verified on nightly CI).
   - **Experimental**: Oracle (Free 23), IBM DB2 LUW (Verified on nightly container runs).
   - **Basic Mode**: Unsupported engines (H2, MySQL 5.7, MariaDB <10.6). Guarantees correctness (zero oversell) using atomic conditional `UPDATE` on stock counter rows.

4. **Fixed Locking Order**:
   To prevent deadlocks under high concurrency:
   Lock Units / Counter Allocation -> Lock Reservation Header -> Lock Master Item Row.

## Consequences
### Positive
- **Database Engine Portability**: App runs seamlessly across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and DB2.
- **Fail-Fast Safety**: Prevents silent misconfigurations or unsupported locking behavior on production databases.
- **Backward & Deployment Safety**: Header-tracked allocation strategy ensures zero stranded reservations during strategy migrations.

### Negative
- **Counter Strategy Serialization**: In Basic mode (`COUNTER`), high-concurrency requests on a single SKU serialize on row locks, limiting flash-sale throughput while maintaining strict correctness (zero oversell).
