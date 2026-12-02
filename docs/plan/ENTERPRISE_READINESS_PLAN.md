# Smart Inventory: Enterprise-Readiness Plan (for an AI coding agent)

> Audience: a small/fast coding agent (e.g. Gemini "lite"-class). Tasks are deliberately small, explicit and self-verifying.
> Place this file at `docs/plan/ENTERPRISE_READINESS_PLAN.md` and create `docs/plan/PROGRESS.md` (T0.1).
> Based on a read of the repository as uploaded (Spring Boot 3.4 / Java 21, React 19, FastAPI, PostgreSQL, Kafka, MongoDB, Redis).

---

## 0. Operating rules (read before every task)

1. **One task = one branch = one small set of commits.** Do not start the next task until the current task's *Verify* block passes.
2. **Read only what the card lists under "Read first".** Do not scan the whole repo. If a name is not in a file you opened, do not invent it. Open the file and copy the real name.
3. **WSL only.** Run Gradle, npm, Python, Docker/Podman inside WSL (see `.gemini/rules.md`).
4. **Commit messages:** plain imperative sentence, **no** `feat:` / `fix:` / `chore:` prefixes. Example: `Add atomic counter reservation allocator`.
5. **Never edit an already-applied Flyway migration** (`V1`..`V6`). Move or add; never change content. Checksums must stay identical for existing PostgreSQL installs.
6. **Never weaken, skip or delete an existing test to make a build pass.** If a test is genuinely wrong, say why in `PROGRESS.md` and make the smallest change.
7. **New Java files** carry the same Apache-2.0 header as existing files.
8. **Scope discipline.** Do not touch `forecasting-service/` or `catalog-service/` unless the card says so. No drive-by refactors.
9. **Two-strike rule.** If acceptance criteria are not met after two honest attempts, write the blocker into `PROGRESS.md` and stop. Do not hack around it.
10. After each task: update `docs/plan/PROGRESS.md` (task id, status, commit hashes, notes, open questions).
11. **Ask the human** (write the question in `PROGRESS.md` and stop) before: choosing between licences or drivers, deleting a component, changing a public API contract, or changing authentication behaviour beyond what a card says.
12. **Never claim support for something you did not run.** A database, a strategy or a feature counts as supported only when a test executed it (see section 2.3).

Standard verify commands (use the ones relevant to the task):

```bash
./gradlew :inventory-service:test                 # unit tests
./gradlew :integration-tests:test                 # integration tests
cd web-ui && npm ci && npm test && npm run build  # frontend
cd forecasting-service && python -m pytest app/   # only if touched
```

Effort tags: **S** under 1 hour, **M** half a day, **L** a day or more. Priority: **P0** blocks any "enterprise" claim, **P1** needed for production, **P2** polish/scale.

---

## Start here

Order of work:
1. T0.1, T0.2.
2. **One agent:** Phase 2 (UI, M1), then Phase 1, then Phases 3, 4, 5, 7, then 6. **Two agents:** Track A = Phase 1, Track B = Phase 2, on separate branches. They can collide in `build.gradle.kts`, `application.yml` and the migration folders, so rebase before every merge and number new migrations after checking the other branch.
3. Do not start a phase's later cards before its earlier ones are merged.

Decisions already made (do not re-open without asking the human):
- Keep `SKIP LOCKED` unit pools as the primary reservation design on every database that supports a skip-locked form.
- Basic mode (`COUNTER`) exists only so unsupported databases stay correct. No sharded counters or optimistic pools for now (section 14).
- PostgreSQL, MySQL 8.4 and MariaDB are certified; SQL Server supported; Oracle and DB2 experimental.
- Existing Flyway migrations are moved, never edited.
- The UI gets full create, edit, adjust, import, supplier and PO workflows (Phase 2).

---

## 1. Why the project is "learning grade" today (evidence)

| ID | Finding | Evidence |
|---|---|---|
| F1 | The multi-database dialect layer is **dead code**. Nothing outside `db/` and its tests calls `QueryDialectFactory` or `getReservationLockQuery`. | `grep` in `inventory-service/src/main`; only the `db/` package references them |
| F2 | `FOR UPDATE SKIP LOCKED` is **hard-coded** in two native queries, so the app is PostgreSQL-only regardless of `INVENTORY_DB_TYPE`. | `InventoryReservationUnitRepository.fetchAvailableUnitsForUpdate`, `OutboxEventRepository` (claim query) |
| F3 | Dialect tests only assert **strings**; no SQL is executed on MySQL/Oracle/MSSQL/DB2. The Oracle and DB2 strings (`FETCH FIRST n ROWS ONLY FOR UPDATE SKIP LOCKED`) are very likely **invalid** on those engines. | `QueryDialectTest` |
| F4 | Migrations are PostgreSQL-flavoured: `BIGSERIAL`, `CREATE INDEX IF NOT EXISTS`, `ADD COLUMN IF NOT EXISTS`, pgvector; only `flyway-database-postgresql` is on the classpath. | `db/migration/V1..V6`, `inventory-service/build.gradle.kts` |
| F5 | `ON CONFLICT (sku) DO UPDATE` upsert is PostgreSQL syntax. | `BulkDataImporter` |
| F6 | "Integration" tests run on **H2 in PostgreSQL mode**, so they cannot catch vendor differences. Testcontainers is in the version catalog but unused. | `integration-tests/src/test/resources/application.yml` |
| F7 | All five JDBC drivers ship in one jar. Licensing differs per driver (MySQL Connector/J is GPL-with-exception, IBM DB2 is proprietary): verify before claiming "100% Apache". | `libs.versions.toml` |
| F8 | SQL is built with `String.format` and "protected" by a regex `SqlInjectionDetector`; `@NoSqlInjection` is applied to ordinary business fields (SKU, warehouse, supplier name), which causes false rejections. The real defence is bind parameters. | `AbstractQueryDialect`, DTO records |
| F9 | **No UI to add or manage stock.** The UI only reads inventory and acts on reservations and PO approve/receive. Backend already offers create, bulk, CSV import, adjust, delete, suppliers, PO create, but the UI never calls them. There is **no update (PUT) endpoint** and **no locations API** despite `LocationEntity`. | `web-ui/src/components/*`, `InventoryController`, `PurchaseOrderController` |
| F10 | UI build failure is masked (`isIgnoreExitValue = true`) and built bundles are committed under `inventory-service/src/main/resources/static`. | `inventory-service/build.gradle.kts` |
| F11 | Reservation pool and master stock can drift; CSV import overwrites quantity and writes the new quantity (not the delta) to the ledger. | README "Known limitations" |
| F12 | Security: public default passwords seeded; JWT kept in `localStorage` (ADR 0016 says HttpOnly cookie, so docs and code disagree); CSRF disabled; actuator CORS `*`; no CSP/HSTS. | `SecurityDataInitializer`, `AuthContext.tsx`, `application.yml` |
| F13 | Docs drift: README says "no login throttling" but `LoginRateLimiterService` exists and is used by `AuthController`; ADR 0002 is "Approved" though reservations are PostgreSQL-only. | README, ADR 0002 |
| F14 | No tenant isolation; `stock_transactions` (V1) has no actor column and adjustments have no idempotency key (confirm no later migration added them). | `V1__init_schema.sql` |
| F15 | Redis admission gate is not wired; Kafka consumer only logs; no distributed tracing. | README status table |

Scorecard (current -> target):

| Dimension | Now | Target |
|---|---|---|
| Functionality / UI completeness | Read-mostly UI | Full create/edit/adjust/import/PO workflows |
| Database portability | PostgreSQL only | PG, MySQL 8, MariaDB certified; SQL Server supported; Oracle/DB2 experimental; basic mode elsewhere |
| Data integrity | Pool/master drift, overwrite imports | Reconciled, delta ledger, idempotent mutations, audit actor |
| Security | Pilot-level | No default creds in prod, cookie session + CSRF, headers, SSO option |
| Reliability | Outbox + ShedLock good | Circuit breakers, DLQ replay, tracing |
| Testing | H2 stand-in | Real-DB matrix, coverage gate, E2E, load test |
| Delivery | Compose/Helm exist | Scanned, SBOM'd, signed, versioned releases |

---

## 2. Database and reservation strategy (becomes ADR 0021)

### 2.1 Skip-locked support by database

| Database | Spelling | Notes |
|---|---|---|
| PostgreSQL 9.5+ | `... FOR UPDATE SKIP LOCKED` | works today |
| MySQL 8.0+, MariaDB 10.6+ | `... LIMIT n FOR UPDATE SKIP LOCKED` | MySQL 5.7 and MariaDB before 10.6 have **no** support |
| SQL Server | `WITH (UPDLOCK, READPAST, ROWLOCK)` | the existing dialect string is plausible |
| Oracle | `FOR UPDATE SKIP LOCKED`, but the row-limiting clause cannot be combined with `FOR UPDATE` in one query block on many versions | needs a subquery form; **unverified until it runs on a container** |
| IBM DB2 LUW | `SKIP LOCKED DATA` clause | different syntax; **unverified until it runs on a container** |
| H2, SQLite, others | not reliable or absent | basic mode only |

### 2.2 Decision (final)

Reference: Shopify Engineering, "Scaling inventory reservations" (https://shopify.engineering/scaling-inventory-reservations). In short: a single row with a quantity column could not take checkout contention, so they moved to one row per unit with `SKIP LOCKED`, a bounded pool per item/location refilled from the ledger, `READ COMMITTED` to avoid gap locks, a key design that gives one lock per row, a fixed lock order, and short transactions, because their real ceiling was database connection hold time. This repository already follows the first part of that design (pool cap 500, inline refill).

1. **Primary strategy: `UNIT_POOL_SKIP_LOCKED`** on every database whose capability probe passes. Each dialect supplies its own spelling; the code must not hard-code one.
2. **Fallback: `COUNTER` (basic mode)** for databases that fail the probe. One atomic conditional `UPDATE` on a single row. Correct (no oversell), but **not** intended for flash-sale traffic, because every reserve on a hot SKU waits on the same row lock.
3. **Deferred, not part of this plan:** sharded counters and the optimistic unit pool (section 14).
4. **Outbox relay needs no skip-locked.** It runs under ShedLock (one active relay cluster-wide, ADR 0019), so the portable path is a plain select plus a conditional `UPDATE ... WHERE id = :id AND status = 'PENDING'` (row count 1 = claimed).
5. **Known hot spot to fix:** `claimReservation` runs `decrementStockIfSufficient` on the single `inventory_items` row (ADR 0011, point 3). T1.7 shortens how long that lock is held.

| Strategy | Mechanism | Works on | Role |
|---|---|---|---|
| `UNIT_POOL_SKIP_LOCKED` | bounded pool of unit rows, claimed with a dialect-specific skip-locked query | PostgreSQL, MySQL 8, MariaDB 10.6+, SQL Server; Oracle and DB2 experimental | default when the probe passes |
| `COUNTER` | `UPDATE ... SET reserved = reserved + :q WHERE available >= :q`; row count 1 = success | every database | basic mode |

`inventory.reservation.strategy = AUTO | UNIT_POOL_SKIP_LOCKED | COUNTER` (default `AUTO`). `AUTO`: probe passes -> unit pool, else counter. An explicit strategy the database cannot support **fails startup** with a clear message. Every reservation header records the `allocation_strategy` that created it, and release, claim and expiry dispatch on that value, so strategy changes and rolling deploys never strand a reservation.

### 2.3 Support tiers (publish this table in README, keep it equal to what CI runs)

| Tier | Databases | Promise | CI |
|---|---|---|---|
| Certified | PostgreSQL 14+, MySQL 8.4, MariaDB 10.6+ (CI uses 11) | full support, including flash-sale load | every pull request (Testcontainers) |
| Supported | SQL Server 2022 | full support once its nightly run is green | nightly, must pass |
| Experimental | Oracle (Free 23), IBM DB2 | works only after the dialect SQL passes on a real container; labelled experimental until green for 4 consecutive weeks; DB2 is community-maintained | nightly, allowed to fail |
| Basic mode | anything failing the probe (MySQL 5.7, MariaDB before 10.6, H2) | correctness only (no oversell); no flash-sale throughput claim; H2 is for dev and tests only | counter strategy forced on PostgreSQL and H2 in the PR run |

---

## 3. Phase 0: baseline (P0)

### T0.1 Baseline and progress file (S)
- **Do:** run the full verify commands on an untouched checkout; record pass/fail and timings in new `docs/plan/PROGRESS.md` with a table (Task, Status, Commits, Notes).
- **Acceptance:** `PROGRESS.md` exists; baseline results recorded; any pre-existing failures listed and **not** fixed here.

### T0.2 Fix documentation drift (S)
- **Read first:** `README.md` (Known limitations, Security gaps), `docs/adr/README.md`, `docs/adr/0002-*.md`, `docs/adr/0016-*.md`, `AuthController.java`, `LoginRateLimiterService.java`, `web-ui/src/context/AuthContext.tsx`.
- **Do:** (a) README: state that login throttling exists (describe what it does after reading it). (b) ADR 0002 status -> "Accepted for PostgreSQL; superseded in part by ADR 0021" (the ADR text for 0021 comes in T1.1). (c) ADR 0016: add a "Current implementation" note saying the UI still uses `localStorage` until T4.2.
- **Acceptance:** no statement in README/ADRs contradicts the code you read. Docs-only diff.

---

## 4. Phase 1: portable, flash-sale-ready reservations (P0)

Order matters: the cards are numbered in execution order. Every database-specific SQL statement must be **executed on a real container** before the README claims support for that database.

### T1.1 Write ADR 0021 and the support matrix (S)
- **Read first:** `docs/adr/0001-*.md`, `0002-*.md`, `0011-*.md`, section 2 of this file.
- **Do:** create `docs/adr/0021-portable-reservation-strategies.md` using sections 2.1 to 2.3 above (state the decision plainly; do not copy the history of how it was reached) (Context, Decision, Consequences, Status "Accepted"). Update ADR 0001 status to "Superseded in part by 0021". Add 0021 to `docs/adr/README.md`. Add a "Database support" table to README.
- **Acceptance:** ADR index lists 0021; README table matches section 2.3. Docs-only diff.

### T1.2 Real-database test harness with Testcontainers (M)
- **Read first:** `gradle/libs.versions.toml` (testcontainers entries), `integration-tests/build.gradle.kts`, `integration-tests/src/test/resources/application.yml`, `InventoryReservationConcurrencyIntegrationTest.java`.
- **Do:**
  1. Add Testcontainers deps to `integration-tests` (JUnit, PostgreSQL, MySQL, MariaDB; MSSQL and Oracle-free added now but used later).
  2. Create `integration-tests/.../support/AbstractDatabaseIT.java`: parameterised over `DatabaseType`; starts the right container (`postgres:16`, `mysql:8.4`, `mariadb:11`); exposes `@DynamicPropertySource` for URL/user/password/driver/Hibernate dialect/`inventory.database.type`.
  3. Select databases with a Gradle property: `./gradlew :integration-tests:test -PdbMatrix=postgresql,mysql`. Default = `postgresql`.
  4. Keep the existing H2 tests running unchanged (rename nothing).
- **Acceptance:** `-PdbMatrix=postgresql` boots the app against a real PostgreSQL container and the existing `InventoryModuleIntegrationTest` passes on it. MySQL is **expected to fail** at this point (vendor migrations arrive in T1.5): record that in `PROGRESS.md`.
- **Don't:** use H2 `MODE=...` as a stand-in for any vendor in new tests.

### T1.3 Capability probe and strategy configuration (M)
- **Read first:** `db/DatabaseType.java`, `db/dialect/QueryDialect.java`, `QueryDialectFactory.java`, `application.yml`.
- **Do:**
  1. New `db/DbCapabilities` (record): `product`, `majorVersion`, `supportsSkipLocked`, `skipLockedSyntax` (enum `FOR_UPDATE_SKIP_LOCKED`, `READPAST`, `DB2_SKIP_LOCKED_DATA`, `NONE`), `maturity` (enum `CERTIFIED`, `SUPPORTED`, `EXPERIMENTAL`, `BASIC`; see section 2.3: PostgreSQL, MySQL 8, MariaDB 10.6+ = CERTIFIED; SQL Server = SUPPORTED; Oracle, DB2 = EXPERIMENTAL; anything failing the probe = BASIC).
  2. New `db/DbCapabilityProbe` bean: open **its own** `Connection` from the `DataSource` (the app sets `hibernate.boot.allow_jdbc_metadata_access=false`, so do not rely on Hibernate metadata), read `DatabaseMetaData.getDatabaseProductName()` and major/minor version, map per section 2.1 (MariaDB reports its own product name; require 10.6+).
  3. New `@ConfigurationProperties("inventory.reservation")` with `strategy` (`AUTO` | `UNIT_POOL_SKIP_LOCKED` | `COUNTER`, default `AUTO`), `hotSkus` (list, default empty; these SKUs get the larger pool), `poolSize` (default 500), `hotPoolSize` (default 1000), `maxConcurrent`, `perSkuMaxConcurrent` (used in T1.8). `AUTO` rule: probe says skip-locked works -> `UNIT_POOL_SKIP_LOCKED`; otherwise `COUNTER`.
  4. Log one INFO line at startup with the detected product, version, capabilities, maturity and the chosen strategy; log a **WARN** for `EXPERIMENTAL` and for `BASIC` (text for BASIC: "Basic reservation mode: correct, but not intended for flash-sale traffic"). Fail startup when an explicit strategy needs a capability the DB lacks.
  5. Make Hibernate's dialect derive from `DatabaseType` when `SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT` is not set.
- **Acceptance:** unit tests for the version/product mapping (table-driven, includes "MySQL 5.7 -> no", "MariaDB 10.5 -> no", "MariaDB 10.6 -> yes"); startup test proves the fail-fast message.
- **Verify:** `./gradlew :inventory-service:test`.

### T1.4 Extract a `ReservationAllocator` port with **no behaviour change** (M)
- **Read first:** `service/InventoryReservationService.java` (entire), `repository/InventoryReservationUnitRepository.java`, `InventoryReservationServiceTest.java`, `ReservationOwnershipTest.java`.
- **Do:**
  1. Create `service/reservation/ReservationAllocator.java`:
     ```java
     public interface ReservationAllocator {
         String strategyName();
         AllocationResult allocate(String sku, int quantity, String reservationId, Instant expiresAt); // runs inside caller's transaction
         void release(String reservationId);   // return stock to available
         void claim(String reservationId);     // convert reservation to consumed stock
         int expire(Instant now, int batchSize);
     }
     ```
     (adapt names to the real service; keep `ReservationResult` and public method signatures of `InventoryReservationService` unchanged).
  2. Move the existing pool logic (fetch units, `replenishPoolFromMasterLedger`, mark RESERVED, release, claim, expiry) into `UnitPoolSkipLockedAllocator implements ReservationAllocator`.
  3. Add an `allocation_strategy` column to `inventory_reservations` (new migration, nullable, default `UNIT_POOL_SKIP_LOCKED` for existing rows); release/claim/expire dispatch to the allocator named on the header.
  4. `InventoryReservationService` keeps idempotency-header handling, TTL rules, metrics and outbox events, and delegates stock movement to the allocator chosen by `AllocatorSelector` (reads T1.3 config).
- **Acceptance:** all existing reservation unit and integration tests pass **unmodified**. Public REST behaviour identical.
- **Don't:** change existing SQL or existing tests. The only schema change allowed in this task is the new `allocation_strategy` column. Everything else is a pure move.

### T1.5 Vendor-aware Flyway migrations (L)
- **Read first:** all `db/migration/V*.sql`, `config/FlywayMigrationConfig.java`, `application.yml` (flyway block).
- **Do:**
  1. Move (do not edit) **every** existing `V*.sql` (V1..V6 plus the migration added in T1.4) into `db/migration/postgresql/`. Checksums stay identical.
  2. Set `spring.flyway.locations=classpath:db/migration/common,classpath:db/migration/{vendor}` (Flyway expands `{vendor}`). Put truly portable DDL in `common/` only when it is portable on all supported engines (start with none).
  3. Author equivalent baselines for `mysql/` (also used for MariaDB; check the vendor folder name Flyway reports), `sqlserver/`, `oracle/`, `db2/` with the **same table/column names** and the same final schema as PostgreSQL at this point (including the T1.4 column). Differences to handle: identity syntax (`AUTO_INCREMENT`, `IDENTITY(1,1)`, `GENERATED BY DEFAULT AS IDENTITY`), no `IF NOT EXISTS` for indexes/columns on most engines (write plain `CREATE INDEX`; Flyway versioning provides idempotence), `TIMESTAMP` vs `DATETIME2`, `TEXT` vs `CLOB`/`NVARCHAR(MAX)`, boolean type, 30-character identifier limit on older Oracle (keep index names short).
  4. pgvector table (`V5`) stays in `postgresql/` only. For other vendors the vector store port (ADR 0013) must degrade gracefully: confirm the code path when the table is absent and add a feature flag `inventory.feedback.vector-store=none|pgvector`.
  5. Add Flyway vendor modules to `build.gradle.kts` (verify exact artifact names for the Flyway version in the Spring Boot 3.4 BOM: `flyway-mysql`, `flyway-sqlserver`, `flyway-database-oracle`, `flyway-database-db2`, `flyway-database-postgresql`).
  6. Hibernate `ddl-auto` stays `validate`; fix entity/column type mismatches the validation reports per vendor.
- **Acceptance:** `-PdbMatrix=postgresql,mysql` both boot and pass `InventoryModuleIntegrationTest`; an existing PostgreSQL database that already ran V1..V6 still starts with **no** Flyway checksum or "moved location" error (test: start a PG container from the old jar state, then from the new).
- **Don't:** use `ALTER TABLE ... ADD COLUMN IF NOT EXISTS` or `CREATE INDEX IF NOT EXISTS` in non-PostgreSQL folders.

### T1.6 Replace hard-coded SKIP LOCKED with a dialect-backed, parameterised DAO (M)
- **Read first:** `InventoryReservationUnitRepository.java`, `db/dialect/*Dialect.java`, `db/dialect/QueryDialectTest.java`.
- **Do:**
  1. Remove the native `@Query` `fetchAvailableUnitsForUpdate`. Add `ReservationUnitLockDao` (JdbcTemplate/`EntityManager`) that asks `QueryDialect` for SQL via a new method `String lockAvailableUnitsSql(int limit)` using **bind parameters** for `sku` (no `String.format` of user data) and returns entities/ids.
  2. Fix each dialect, then **run it on a real container** (T1.2) before trusting it:
     - PostgreSQL, MySQL 8, MariaDB 10.6+: `... WHERE sku = ? AND status = 'AVAILABLE' ORDER BY id LIMIT ? FOR UPDATE SKIP LOCKED`
     - SQL Server: `SELECT TOP (?) ... FROM inventory_reservation_units WITH (UPDLOCK, READPAST, ROWLOCK) WHERE ...`
     - Oracle (**experimental**): lock by id using a subquery: `SELECT * FROM units WHERE id IN (SELECT id FROM units WHERE sku=? AND status='AVAILABLE' FETCH FIRST ? ROWS ONLY) FOR UPDATE SKIP LOCKED`, then loop until enough rows are locked or no more candidates (it may return fewer than asked under contention).
     - DB2 (**experimental**): use its `SKIP LOCKED DATA` form (`... FETCH FIRST ? ROWS ONLY FOR UPDATE WITH RS USE AND KEEP UPDATE LOCKS SKIP LOCKED DATA`); verify on the DB2 container or mark DB2 "unverified" in the matrix.
  3. Where a dialect cannot support skip-locked (probe says NONE), `lockAvailableUnitsSql` throws `UnsupportedOperationException` and the selector never picks `UNIT_POOL_SKIP_LOCKED`.
  4. Rewrite `QueryDialectTest` to keep string assertions **and** add execution tests per container.
- **Acceptance:** `UnitPoolSkipLockedAllocator` passes the concurrency test on PostgreSQL and MySQL 8; Oracle/MSSQL tests exist and are tagged `@Tag("nightly")`.
- **Don't:** leave any `String.format` that embeds user input into SQL.

### T1.7 Flash-sale hardening of the unit-pool path (L, P0)
Lessons taken from the Shopify write-up, mapped to this repo. **Measure before and after each step** and record numbers in `PROGRESS.md`.
- **Read first:** `InventoryReservationService` (`reserveStock`, `claimReservation`, `replenishPoolFromMasterLedger`), `model/InventoryReservationUnit.java`, `repository/InventoryRepository.java` (`decrementStockIfSufficient`, `findBySkuForUpdate`), `db/DatabaseTransactionManager.java` (has an unused `executeWithIsolation`), the reaper job in the same service.
- **Do:**
  1. **Isolation.** Run reserve, claim, release, expire and replenish with `READ COMMITTED` (`@Transactional(isolation = Isolation.READ_COMMITTED)`). PostgreSQL already defaults to it; MySQL/MariaDB default to REPEATABLE READ, which takes gap locks on `SELECT ... FOR UPDATE SKIP LOCKED` over an empty or sparse pool and can deadlock with the refill insert. Test on the MySQL 8 container: drain the pool to zero, then run 50 concurrent reserves; expect zero deadlocks.
  2. **One lock per row on MySQL.** On the MySQL container, reserve one unit and inspect `performance_schema.data_locks`. If you see two record locks per claimed unit (secondary index plus clustered key), try a clustered key that starts with the filter columns (`sku`, then `id`) in the `mysql/` migration. Keep the change only if lock count drops and all tests pass.
  3. **Fixed lock order everywhere:** units -> reservation header -> master item. Put it in a class-level comment and ADR 0021. Add a 5-minute soak test mixing reserve, claim, release and expire on one SKU; fail on any deadlock or lock-timeout exception.
  4. **Replenishment.** (a) Add a ShedLock background job that tops up a SKU's pool when `available < 40%` of the pool cap (hot SKUs first). (b) Keep inline refill as the fallback, but guarantee a **single refiller per SKU**: waiters re-check the pool after the lock instead of each inserting. (c) Replace the two `COUNT(*)` queries per refill with one `GROUP BY status` query. (d) Pool cap from config (`poolSize` 500, `hotPoolSize` 1000). Document how to size it: peak reservations per second x refill latency x 2 to 3.
  5. **Shorten the master-row lock at claim.** In `claimReservation`, make `decrementStockIfSufficient` the **last** write before commit (after unit update, ledger row, outbox event, header update) and remove the extra `findBySku` read after it (return the new quantity from the update or read it after commit).
  6. **Cutover safety.** Add a kill switch property that forces the previous strategy; the header's `allocation_strategy` (T1.4) makes switching safe.
- **Acceptance:** on PostgreSQL and MySQL 8, 2,000 concurrent reserves against one SKU with 1,000 units: exactly 1,000 succeed, zero deadlocks, zero oversell, and the before/after reservations-per-second and p99 are recorded.

### T1.8 Connection budget, bulkhead and admission control (M, P0)
Shopify's real ceiling was **connection hold time**, not query speed. Here the risk is sharper: virtual threads are enabled but Hikari has `maximum-pool-size: 30` and `connection-timeout: 5000`, so a flash sale can park thousands of requests waiting for 30 connections and starve login and stock views.
- **Read first:** `application.yml` (hikari, threads), `controller/InventoryReservationController.java`, `service/AdmissionGate.java`, `FlashSaleAdmissionGate.java`, `InMemoryAdmissionGate.java`, `config/CorrelationIdFilter.java`.
- **Do:**
  1. **Attribute connection time.** Add a Hibernate `StatementInspector` that prefixes SQL with `/* conn_tag:<name> */` (reserve, claim, release, adjust, list, ...), and a Micrometer timer `db.transaction.seconds{tag}` around each `@Transactional` boundary (aspect). Add the metric to the Grafana dashboard with Hikari `pending` and `active`.
  2. **Bulkhead.** A semaphore for the reservation path (`maxConcurrent`, default 20 of 30 connections) and a per-SKU limit (`perSkuMaxConcurrent`, default 10). When full, return **429 with `Retry-After`** immediately instead of waiting for a connection.
  3. **Admission gate.** Wire `AdmissionGate` in front of reserve behind `inventory.flash-sale.gate.enabled=false`; use the Redis gate when Redis is configured, `InMemoryAdmissionGate` otherwise; document fail-open versus fail-closed when Redis is down (default: fail-open to the in-memory gate).
  4. **Sold-out short-circuit.** After a genuine `INSUFFICIENT_STOCK` for a SKU, cache "sold out" for 1 to 2 seconds and answer repeats without touching the database; invalidate on release, expiry, adjust and receive events.
  5. **Short transactions.** No HTTP call (catalog, forecasting), no file I/O and no per-request INFO logging inside reserve or claim transactions; add an ArchUnit test that forbids those client classes in the reservation service.
- **Acceptance:** load test of 1,000 concurrent clients on one hot SKU plus 200 clients doing normal `GET /api/inventory`: normal-traffic p99 stays within 2x of its idle value, Hikari `pending` never exceeds the configured cap, excess hot-SKU traffic receives 429, and there is zero oversell.

### T1.9 `CounterReservationAllocator`: basic mode for databases without skip-locked (M)
- **Why:** a database that fails the capability probe (MySQL 5.7, MariaDB before 10.6, H2, others) must still be **correct**. This mode guarantees no oversell. It makes **no flash-sale throughput promise**, because one counter row serialises a hot SKU.
- **Read first:** `model/StockPositionBucket.java`, `model/StockPosition.java`, `repository/StockPositionBucketRepository.java` (`reserveFromBucket`, `claimFromBucket`), `db/migration/postgresql/V2__multi_location_stock_positions.sql`, ADR 0011 (reservation protocol).
- **Do:**
  1. Confirm `reserveFromBucket` has the guard `(on_hand - reserved - safety) >= :qty` in its WHERE clause and returns the row count. If the guard is missing, add it plus a test.
  2. Add a migration (every vendor folder) creating `inventory_reservation_allocations(reservation_id PRIMARY KEY, sku, location_id, bucket_id, quantity)` so release, claim and expiry can reverse exactly what was reserved.
  3. `allocate`: call `reserveFromBucket(sku, locationId, 0, qty)` (bucket 0 only). Row count 1 -> insert the allocation row; row count 0 -> throw the **same** insufficient-stock exception the unit pool throws, so API behaviour is identical. Make this `UPDATE` the **last write before commit**.
  4. `release` (decrement `reserved_quantity` using the allocation row), `claim` (`claimFromBucket`), `expire` (find expired PENDING headers, release them, bounded batch).
  5. Keep stock positions in sync: an idempotent backfill from `inventory_items.quantity`, and the same position update on adjust, CSV import and PO receive, so the counter never drifts from master stock.
  6. README: add a "Basic mode" section stating what it guarantees and what it does not.
- **Acceptance:** unit tests for success, shortfall, release, claim, expiry. Concurrency test: 200 threads each reserving 1 unit against 100 units gives exactly 100 successes, final `reserved == 100`, and `on_hand - reserved == 0`. The test runs on H2 **and** on PostgreSQL with `inventory.reservation.strategy=COUNTER` forced.
- **Don't:** use `SKIP LOCKED`, `FOR UPDATE`, `ON CONFLICT`, `LIMIT` or any vendor syntax here. Do **not** implement bucket sharding (K > 1); it is in the deferred backlog (section 14). Do not make this the default where the probe passes.

### T1.10 Portable outbox claim (S)
- **Read first:** `repository/OutboxEventRepository.java`, `kafka/OutboxRelayService.java`, `config/ShedLockConfig.java`, `OutboxClaimTest.java`, `OutboxRelayServiceTest.java`.
- **Do:** add a second claim implementation `ConditionalUpdateOutboxClaimer`: select a page of PENDING/FAILED ids ordered by `created_at`, then for each id run `UPDATE outbox_events SET status='PROCESSING', claimed_at=? WHERE id=? AND status IN ('PENDING','FAILED')`; only rows with update count 1 are dispatched. Add a reaper for rows stuck in PROCESSING longer than a timeout. Select the implementation by the same capability probe (PG keeps SKIP LOCKED if you want; portable path is the default elsewhere). Needs a migration adding `claimed_at` (portable DDL; see T1.5 for vendor folders).
- **Acceptance:** existing outbox tests pass; new test shows two relay instances never publish the same event twice; the reaper recovers a stuck row.

### T1.11 Portable bulk upsert (S)
- **Read first:** `importer/BulkDataImporter.java`, `BulkDataImporterTest.java`, `QueryDialect.java`.
- **Do:** add `String upsertInventoryItemSql()` to `QueryDialect`: PostgreSQL `ON CONFLICT (sku) DO UPDATE`, MySQL/MariaDB `ON DUPLICATE KEY UPDATE`, SQL Server/Oracle/DB2 `MERGE`. Importer asks the dialect. Fallback when unsure: `UPDATE ... WHERE sku=?`, and if row count is 0 then `INSERT`.
- **Acceptance:** import test passes on PostgreSQL and MySQL containers; re-importing the same CSV is idempotent.

### T1.12 Driver packaging and licence check (S)
- **Read first:** `inventory-service/build.gradle.kts`, `gradle/libs.versions.toml`, `LICENSE`.
- **Do:** make drivers selectable with `-PdbDrivers=postgresql,mysql,mariadb,sqlserver`. Default image bundles PostgreSQL, MariaDB (Connector/J is LGPL) and SQL Server drivers. Oracle and DB2 drivers are `compileOnly` and **not bundled** (experimental tier): document "bring your own driver" through a mounted directory on the loader path in the Dockerfile. Add `docs/THIRD_PARTY_LICENSES.md` listing each driver's licence; read each driver's published licence yourself, do not assume. If the MySQL driver is kept, record its licence terms there; **ask the human** (rule 11) which MySQL-family driver to bundle.
- **Acceptance:** the default image builds and runs on PostgreSQL; documentation shows how to add the Oracle or DB2 driver.

### T1.13 Cross-database invariant test and CI matrix (M)
- **Read first:** `.github/workflows/ci.yml`, `InventoryReservationConcurrencyIntegrationTest.java`, the harness from T1.2.
- **Do:** create `ReservationInvariantIT`. For each database in the matrix it runs with the strategy `AUTO` selects: N threads randomly reserve, claim and release against M units; assert (1) never oversold, (2) `on_hand - reserved >= 0` at all times, (3) when all reservations are released or claimed, the totals reconcile with the `stock_transactions` ledger. Also run it with `strategy=COUNTER` on PostgreSQL and on H2.
- **CI:** PR workflow matrix `db: [postgresql, mysql, mariadb]` (must pass to merge). Nightly workflow (cron) adds `sqlserver` (must pass) and `oracle`, `db2` with `continue-on-error: true`, results written to the job summary. Experimental jobs never block a merge.
- **Acceptance:** the PR workflow is green on the three certified databases; the nightly workflow file exists and is scheduled; the support table in README matches what CI actually runs.

---

## 5. Phase 2: inventory management UI and the backend gaps behind it (P0)

What exists today: `POST /api/inventory` (ADMIN, MANAGER, ENTRY_OPERATOR), `POST /api/inventory/bulk`, `POST /api/inventory/import/file` and `/import/csv` (ADMIN, MANAGER), `POST /api/inventory/{sku}/adjust`, `DELETE /api/inventory/{sku}` (ADMIN), `GET /api/inventory/{sku}/transactions`, `GET /api/inventory/{sku}/locations`, `POST /api/inventory/po`, `GET|POST /api/inventory/suppliers`. The UI calls none of the write endpoints except PO approve/receive and reservations.

Role rules the UI must mirror: **view** = all roles; **create / adjust / PO** = ADMIN, MANAGER, ENTRY_OPERATOR; **CSV import** = ADMIN, MANAGER; **delete** = ADMIN.

### T2.1 Backend: update, search/filter and locations APIs (M)
- **Read first:** `controller/InventoryController.java`, `service/InventoryService.java`, `model/InventoryItem.java`, `model/LocationEntity.java`, `repository/LocationRepository.java`, `repository/InventoryRepository.java`, `dto/PagedResponse.java`, `exception/GlobalExceptionHandler.java`, `config/SecurityConfig.java`.
- **Do:**
  1. `PUT /api/inventory/{sku}` updating `reorderThreshold` and `warehouseLocation` only (quantity changes must go through `/adjust` so the ledger stays complete). DTO `UpdateInventoryItemRequest` with the same validation rules as `CreateInventoryItemRequest`. Role: ADMIN, MANAGER, ENTRY_OPERATOR. Optimistic-lock conflict returns **409** with a clear message (map `ObjectOptimisticLockingFailureException` in `GlobalExceptionHandler`).
  2. Extend `GET /api/inventory` with optional `q` (SKU contains, case-insensitive), `location`, `lowStock=true` (`quantity <= reorderThreshold`), `sort=sku|quantity|updatedAt,asc|desc`. Keep the existing `PagedResponse` envelope (ADR 0018). Use JPA `Specification` or JPQL with bind parameters; **no** string-built SQL.
  3. `LocationController`: `GET /api/inventory/locations`, `POST /api/inventory/locations` (ADMIN, MANAGER). Add DTO and validation.
  4. Update `SecurityConfig`/`@PreAuthorize` consistently; add controller tests for each role (allowed and forbidden).
- **Acceptance:** `./gradlew :inventory-service:test` green, including 403 tests for USER on write endpoints and a 409 test.
- **Don't:** remove `@NoSqlInjection` yet (that happens in T4.4).

### T2.2 UI foundation: API layer, types, errors, permissions (M)
- **Read first:** `web-ui/src/App.tsx`, `components/Navbar.tsx`, `context/AuthContext.tsx`, `main.tsx`, `vite.config.ts`, `package.json`.
- **Do:**
  1. Create `web-ui/src/api/` with `client.ts` (one axios instance, attaches auth, normalises errors into `{status, message, fieldErrors?}` by reading `GlobalExceptionHandler` to learn the real error shape), `inventory.ts`, `suppliers.ts`, `purchaseOrders.ts`, `locations.ts`, and `types.ts` mirroring the DTO records. Move existing inline `axios` calls in components to these modules **only when you touch that component** (do not rewrite all at once).
  2. Wrap the app in a TanStack Query `QueryClientProvider` (`@tanstack/react-query` is already a dependency). Standard query keys: `['inventory', params]`, `['inventory', sku]`, `['suppliers']`, `['locations']`.
  3. `hooks/useCan.ts`: `useCan('inventory:create' | 'inventory:adjust' | 'inventory:import' | 'inventory:delete' | 'po:create')` derived from roles in `AuthContext`.
  4. `components/ui/Toast` (tiny, no new dependency) and `components/ui/Modal` (accessible: focus trap, ESC, `aria-modal`). Use existing Tailwind classes and brand colours from `docs/BRAND_GUIDELINES.md`.
- **Acceptance:** `npm test` and `npm run build` pass; unit tests for `useCan` (each role) and error normalisation.

### T2.3 "Add item" form (M)
- **Read first:** `components/InventoryTable.tsx`, `components/Navbar.tsx`, `dto/CreateInventoryItemRequest.java` (validation limits), `api/inventory.ts` (from T2.2).
- **Do:** add an **Add Item** button (visible only if `useCan('inventory:create')`) on the stock table opening a modal with fields: SKU (required, max 100), Initial quantity (integer >= 0), Reorder threshold (integer >= 0), Warehouse location (select populated from `GET /api/inventory/locations`, with "Add new location" for ADMIN/MANAGER). Client-side validation mirrors the server limits; server `fieldErrors` are shown under the right input; success shows a toast and invalidates `['inventory']`. Pressing Enter submits; Submit is disabled while pending (prevents double-create).
- **Acceptance:** RTL tests: renders for MANAGER, hidden for USER; shows inline errors; submits the exact JSON body the backend expects; displays a duplicate-SKU error returned by the server.

### T2.4 Edit item, adjust stock and ledger drawer (M)
- **Read first:** `dto/StockAdjustmentRequest.java`, `docs/adr/0014-stock-transaction-type-taxonomy.md`, `InventoryController.adjust` and `transactions` handlers.
- **Do:** row action opens a drawer with three tabs: **Details/Edit** (reorder threshold, location via `PUT`), **Adjust stock** (signed quantity change, transaction type dropdown limited to the ADR 0014 values, optional reference id, shows resulting quantity; block adjustments that would make stock negative with a clear message), **History** (paged `GET /{sku}/transactions`). Delete (ADMIN only) uses a confirm dialog that requires typing the SKU.
- **Acceptance:** RTL tests for each tab; adjust sends `{quantityChange, transactionType, referenceId}`; 409 shows "Someone else changed this item. Reload" with a reload button.

### T2.5 CSV import wizard (M)
- **Read first:** `importer/BulkDataImporter.java`, `dto/BulkImportResult.java`, `samples/inventory_import_template.csv`, `InventoryController` import handlers.
- **Do:** ADMIN/MANAGER only. Steps: (1) choose file, with a "Download template" link (serve the sample file from `web-ui/public/templates/`); (2) client-side preview of the first 20 rows and header check (`sku,quantity,reorder_threshold,warehouse_location`), reuse the already-installed `xlsx` package to parse, no new dependency; (3) upload to `POST /api/inventory/import/file` (multipart), show `BulkImportResult` (created/updated/failed with row-level errors, downloadable error list). Warn clearly that import **overwrites quantities** until T3.2 ships.
- **Acceptance:** RTL tests with a valid file, a file with a bad header, and a partial-failure response.

### T2.6 Suppliers and purchase-order creation (M)
- **Read first:** `components/PurchaseOrdersView.tsx`, `dto/CreateSupplierRequest.java`, `dto/CreatePurchaseOrderRequest.java`, `PurchaseOrderController.java`.
- **Do:** Suppliers sub-tab (list + create form: code, name, contact email, lead time days >= 1). "New purchase order" modal: pick supplier, add line items (SKU autocomplete from inventory, quantity > 0), submit to `POST /api/inventory/po`; list shows status and existing approve/receive buttons gated by role.
- **Acceptance:** RTL tests: create supplier, create PO with 2 lines, validation errors.

### T2.7 Inventory table: server-side paging, search, filters (M)
- **Read first:** `components/InventoryTable.tsx` (currently fetches `page=0&size=100`), `@tanstack/react-table` usage.
- **Do:** replace the 100-row cap with server-side pagination (page size 25/50/100), debounced search box (`q`), filters (location, low stock only), sortable columns. URL query string reflects state so views are shareable.
- **Acceptance:** test that changing filters triggers the right API params; table never loads more than one page.

### T2.8 UI quality gates and build integrity (S)
- **Read first:** `inventory-service/build.gradle.kts` (`buildWebUi`), `.github/workflows/ci.yml`, `.gitignore`.
- **Do:** (1) remove `isIgnoreExitValue = true` so UI build failures fail the Gradle build; (2) stop committing built bundles: add `inventory-service/src/main/resources/static/assets/` to `.gitignore`, build the UI in the Docker build stage and CI, and `git rm --cached` the committed bundle files (check `Dockerfile` copies the freshly built output); (3) add a Playwright smoke test (`web-ui/e2e/inventory.spec.ts`): log in as manager -> add item -> adjust +5 -> see it in the table -> history shows the adjustment. Run it in CI against the Compose stack.
- **Acceptance:** CI fails when `npm run build` fails; fresh clone builds and serves the UI; Playwright test green.

---

## 6. Phase 3: data correctness and auditability (P0/P1)

For each task below, first write a 10-line sub-plan in `PROGRESS.md`, then implement. Acceptance is the contract.

| ID | Task | Acceptance |
|---|---|---|
| T3.1 (L, P0) | **Reconcile reservation pool and master stock.** Treat `inventory_items.quantity` plus the append-only `stock_transactions` ledger as the source of truth. Add a scheduled (ShedLock) reconciliation job that compares it with the active reservation state (unit-pool rows, or counter totals in basic mode) and **reports** drift via a metric and a `GET /api/admin/reconciliation` report. An adjustment that would drop stock below the currently reserved quantity must be rejected at adjust time, so a claim never fails after a successful reserve. | Test: reserve 5 of 10, adjust -8 -> adjustment rejected (would breach reserved) or reserve fails; no claim-time failure path remains. Drift gauge is 0 in the happy-path integration test. |
| T3.2 (M, P0) | **Import writes deltas.** CSV import computes `new - old` per SKU, writes one ledger row per change with type `IMPORT_ADJUSTMENT`, and updates stock positions through the same code path as `/adjust`. Add a transaction-type whitelist (enum) validated server-side. | Re-importing an unchanged file writes **zero** ledger rows; ledger sum always equals quantity. |
| T3.3 (M, P0) | **Actor + idempotency on mutations.** Add `created_by` (and `source`) to `stock_transactions` through a vendor-aware migration (all folders). Accept an `Idempotency-Key` header on `POST /api/inventory`, `/adjust`, `/bulk`, `/po`: store key + request hash + response for 24h in a new table; replay returns the original response; same key with a different body returns 422. | Test: same key twice yields one ledger row; different body yields 422; actor is the JWT subject. |
| T3.4 (L, P1) | **Multi-location read path (ADR 0011 phase 1).** Expose per-location positions (`GET /{sku}/locations` already exists) in the UI item drawer, add `POST /api/inventory/transfers` (location to location, atomic, ledger pair `TRANSFER_OUT`/`TRANSFER_IN`). The AI context must use total across locations. | Transfer test: totals unchanged, both ledger rows share a `reference_id`; UI shows per-location table. |
| T3.5 (S, P1) | **Soft delete.** `DELETE` marks `deleted_at` and hides from lists; blocked if active reservations or open PO lines exist. | Test for both blocking cases and for restoring by SKU re-create. |

---

## 7. Phase 4: security hardening (P0)

| ID | Task | Acceptance |
|---|---|---|
| T4.1 (S) | **`prod` profile fails fast.** On profile `prod`: refuse to start if any default password equals the public default, if `APP_JWT_SECRET` is blank/short (<32 bytes), or if CORS is `*`. Seed users only when explicit env passwords are provided. Dev profile keeps current behaviour with a loud warning. | Startup tests for each refusal. |
| T4.2 (M) | **HttpOnly cookie session (match ADR 0016).** Login sets `Secure; HttpOnly; SameSite=Lax` cookie; remove `localStorage` token usage in `AuthContext.tsx`; **re-enable CSRF** (cookie + `X-XSRF-TOKEN` double-submit) because cookie auth makes the current `csrf.disable()` unsafe; keep `Authorization: Bearer` for service-to-service calls only. Logout clears the cookie. | UI works with no token in storage (Playwright asserts `localStorage` has none); CSRF test: state-changing request without token returns 403. |
| T4.3 (S) | **Headers and actuator.** Add CSP (self + needed fonts), HSTS (prod), `X-Content-Type-Options`, `Referrer-Policy`, `Permissions-Policy`; actuator CORS from env (not `*`), `/actuator/prometheus` restricted to a scrape token or network policy, `info` trimmed. | Header assertions in a MockMvc test. |
| T4.4 (M) | **Parameterised SQL is the defence.** Audit every `String.format`/concatenated SQL (`grep -rn "String.format" db/` and `executeCustom*`). Convert to bind parameters. Remove `@NoSqlInjection`/`@NoPii` from **business fields** (SKU, warehouse, supplier names) and replace with explicit regex/length validation (for example SKU `^[A-Za-z0-9._\-/]{1,100}$`). Keep the detector only as a log-only signal. | Test: SKU `O'BRIEN-1` style legitimate values accepted where the allow-list permits; no SQL built from request data remains. |
| T4.5 (L, P2) | **OIDC resource-server mode** (`inventory.security.mode=local|oidc`): validate JWTs from Keycloak/Entra/Okta, map `roles`/`groups` claims to the existing roles. Provide a Keycloak service in the dev Compose file and a doc. | Integration test with a signed test JWT in oidc mode. |
| T4.6 (M) | **Supply chain.** CI: dependency vulnerability scan (OWASP Dependency-Check or Trivy fs), container image scan, SBOM (CycloneDX) artifact, CodeQL, secret scan already present. Pin base image digests; upgrade the pending spreadsheet-library finding noted in README. Add Dependabot/Renovate config. | CI fails on HIGH/CRITICAL findings with documented suppressions only. |
| T4.7 (S) | **Infra defaults.** Dev Compose binds ports to `127.0.0.1`; MongoDB and Redis require auth; Helm uses `existingSecret` references (no inline secrets); NetworkPolicy already present, verify it denies by default. | `helm template` shows no plaintext secrets; compose smoke test passes. |

---

## 8. Phase 5: reliability and observability (P1)

| ID | Task | Acceptance |
|---|---|---|
| T5.1 (M) | **Resilience4j** on calls to catalog-service and forecasting-service: timeout, retry with jitter (idempotent GET only), circuit breaker, bulkhead; documented fallbacks (the catalog cache already exists, ADR 0007). | Chaos test: forecasting down, inventory endpoints still 200; breaker state exported as metrics. |
| T5.2 (M) | **OpenTelemetry tracing + JSON logs.** Micrometer Tracing bridge, OTLP exporter, trace id replaces/extends `correlationId`; propagate to the Python service; `logstash-logback-encoder` JSON profile for containers. Add an OTel collector + Tempo/Jaeger to the optional Compose profile. | One request shows spans across inventory -> forecasting in the trace UI. |
| T5.3 (M) | **Kafka consumers and DLQ.** Document and implement idempotent consumption (event id dedupe table); admin endpoints (ADMIN) to list dead-lettered outbox rows and **replay** one or all; UI page under Admin. | Test: replay moves DEAD -> PENDING and the event is delivered once. |
| T5.4 (S) | **Redis admission gate: wire or delete.** Default decision: **wire it** (done in T1.8), since flash-sale load shedding is a core requirement. Record any deviation in `PROGRESS.md`. Wire option: call `FlashSaleAdmissionGate` in the reservation controller behind `inventory.flash-sale.gate.enabled=false`. Delete option: remove component, tests and README claims. | No orphan component; README matches reality. |
| T5.5 (M) | **Operations docs.** Runbooks: backup/restore per database, DR, migrating a PostgreSQL install to the new Flyway locations, scaling the relay, rotating JWT secret. Define SLOs (availability 99.9%, reserve p99 < 300 ms at stated load) with matching Prometheus alerts. | Docs exist; alert rules lint with `promtool check rules`. |
| T5.6 (S) | **Graceful shutdown and pool guidance.** `server.shutdown=graceful`, Hikari sizing doc per database, readiness fails when DB capability probe or migrations fail. | Kill -TERM test finishes in-flight requests. |

---

## 9. Phase 6: API and platform (P2)

| ID | Task | Acceptance |
|---|---|---|
| T6.1 (M) | **Versioned API and RFC 7807.** Serve under `/api/v1` (keep `/api` as deprecated alias for one release with `Deprecation` header); errors as `application/problem+json`; publish the OpenAPI spec as a CI artifact and add contract tests (springdoc snapshot diff fails CI on breaking change). | Snapshot test; UI updated to `/api/v1`. |
| T6.2 (L) | **Inbound ERP/POS webhooks.** `POST /api/v1/webhooks/{source}` with HMAC-SHA256 signature + timestamp (replay window 5 min), idempotency by event id, mapped to adjustments (reuses T3.3). | Tests: bad signature 401, replay 409/200-idempotent, valid event creates ledger row. |
| T6.3 (S) | **Multi-tenancy decision (ADR only).** Evaluate `tenant_id` column + Hibernate `@Filter` vs schema-per-tenant vs single-tenant deployment per customer; record the decision and cost. Do not implement in this phase. | ADR merged. |
| T6.4 (M) | **Catalog join.** Resolve the known "valuation unavailable" gap: a server-side summary endpoint joins stock with catalog prices (cached) and the dashboard shows valuation. | Dashboard shows a value; works when catalog is down (stale-with-flag). |

---

## 10. Phase 7: quality gates and delivery (P1)

| ID | Task | Acceptance |
|---|---|---|
| T7.1 (S) | **Coverage gate.** JaCoCo for Java (fail below 70% line coverage on `service`, `controller`, `db` packages, raise over time), `pytest-cov` for Python, Vitest coverage for web-ui. | CI fails when below threshold. |
| T7.2 (M) | **Flash-sale load test in CI (nightly).** k6 scenario: one hot SKU with 1,000 to 5,000 units, 2,000 virtual users in a burst, plus steady normal traffic (`GET /api/inventory`, login). Pass criteria: successful reservations equal available stock, **zero oversell** (final reconciliation call), zero deadlocks, hot-SKU p99 within the SLO, normal-traffic p99 within 2x of idle, Hikari `pending` under cap. Run on each certified database with the unit-pool strategy; publish results as an artifact. Basic mode (`COUNTER`) is **not** load-tested for throughput; only its correctness (no oversell) is. | Nightly workflow produces a report; any criterion breach fails the job. |
| T7.3 (M) | **Release pipeline.** Semantic version tags, build and push multi-arch images with digests, cosign signing, SBOM attached, GitHub Release with changelog, Helm chart version bump. | Dry-run on a tag in a fork produces signed images. |
| T7.4 (S) | **Repo hygiene.** Ensure `__pycache__/` and `*.pyc` are not tracked; large binaries (`intent_classifier.joblib`, datasets) move to Git LFS or a documented download step; `.gitignore` updated. | `git ls-files` shows none of these. |

---

## 11. Execution order and dependencies

```
T0.1 -> T0.2
T1.1 -> T1.2 -> T1.3 -> T1.4 -> T1.5 -> T1.6 -> T1.7 -> T1.8 -> T1.9 -> T1.10 -> T1.11 -> T1.12 -> T1.13   # Phase 1 is numbered in execution order
T2.1 -> T2.2 -> T2.3 -> T2.4 -> T2.5 -> T2.6 -> T2.7 -> T2.8                                             # Phase 2 may start after T0.1
T3.1, T3.2, T3.3 after T1.7 ; T4.1, T4.3 anytime ; T4.2 after T2.8 ; T4.4 after T1.6
Phases 5-7 after Phases 1-4 are merged
```

Recommended milestones:
1. **M1 "Usable"**: Phase 2 done. Users can add, edit, adjust, import and order from the UI.
2. **M2 "Portable and flash-sale ready"**: Phase 1 done. PostgreSQL, MySQL 8.4 and MariaDB certified on every PR; SQL Server nightly; Oracle/DB2 experimental; basic mode documented.
3. **M3 "Trustworthy"**: Phases 3 and 4 done. Ledger reconciles; no default credentials in prod; cookie session.
4. **M4 "Operable"**: Phases 5 and 7 done. Tracing, DLQ replay, SLOs, load test, signed releases.

---

## 12. Definition of Done (every task)

- [ ] Acceptance criteria of the card met, each with an automated test or a documented manual check.
- [ ] Verify commands pass locally in WSL; CI green.
- [ ] No existing test removed or weakened; no applied migration edited.
- [ ] README/ADR/runbook updated if behaviour or configuration changed.
- [ ] `docs/plan/PROGRESS.md` updated; commits use plain imperative titles with no type prefix.
- [ ] Every new migration exists in **every** vendor folder created by T1.5 (PostgreSQL, MySQL, SQL Server, Oracle, DB2) with the same version number.
- [ ] No new secret, default password or `String.format` SQL introduced.

## 13. What "enterprise grade" means for this project (exit criteria)

0. A single hot SKU survives a 2,000-user burst with zero oversell, zero deadlocks and bounded impact on unrelated endpoints (T1.7, T1.8, T7.2).
1. The same codebase passes the reservation invariant test on PostgreSQL, MySQL and MariaDB (every PR) and SQL Server (nightly); Oracle and DB2 are labelled experimental until their nightly runs are green; the README support table equals what CI runs.
2. A user with the right role can create, edit, adjust, import and delete stock and raise purchase orders entirely from the UI.
3. Stock, reservations and ledger reconcile automatically; every change has an actor and is idempotent.
4. Production start-up refuses insecure configuration; sessions are HttpOnly cookies with CSRF; headers and scanning are enforced in CI.
5. Failures degrade gracefully (circuit breakers, DLQ replay), and every request is traceable end to end.
6. Releases are versioned, scanned, signed and reproducible, and there are runbooks for backup, restore and upgrade.

## 14. Deferred backlog (do not start unless the human asks)

| Item | Why deferred | Trigger to revisit |
|---|---|---|
| `SHARDED_COUNTER` (K bucket rows per SKU, probe all buckets before "sold out", rebalance job) | Most code, awkward last-units behaviour, must be proven by load test; serves only databases without skip-locked that also run flash sales | A real user on such a database needs hot-SKU throughput |
| `UNIT_POOL_OPTIMISTIC` (randomised candidate ids, conditional update, retry with jitter) | Same audience; complex retry behaviour | Same as above |
| Batched claim applier (accumulate claims per SKU, apply one master update per 50 to 100 ms) | Needs an ADR; changes consistency timing | T7.2 shows the claim hot row is the bottleneck |
| Cart-level `reserveBatch` for multi-line orders | Not required by the current API | A client needs multi-SKU atomic reserve |
| Multi-tenancy implementation | T6.3 produces the decision only | A customer needs shared-deployment isolation |
| Auto-promotion of SKUs to the hot list | Manual `hotSkus` list is enough first | Operators miss hot SKUs |
