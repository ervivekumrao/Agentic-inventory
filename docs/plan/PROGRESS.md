# Execution Progress

## Baseline Test Results (T0.1)

Baseline recorded on untouched repository (`main` branch):

| Test Suite | Status | Results | Notes / Timings |
|---|---|---|---|
| `:inventory-service:test` | PASSED | 188 passed, 0 failed, 0 skipped | Unit tests pass |
| `:integration-tests:test` | PASSED | 6 passed, 0 failed, 0 skipped | Integration tests pass (H2 DB) |
| `web-ui` (`npm test` & `npm run build`) | PASSED | 1 passed, 0 failed, 0 skipped | Vitest unit test passes, Vite build succeeds |
| `forecasting-service` (`pytest app/`) | PASSED | 37 passed, 0 failed, 0 skipped | Pytest unit tests pass |

---

## Task Progress Log

| Task ID | Description | Status | Commits | Notes / Open Questions |
|---|---|---|---|---|
| T0.1 | Baseline and progress file | COMPLETED | 1235a6b | Created `docs/plan/ENTERPRISE_READINESS_PLAN.md` and `docs/plan/PROGRESS.md`; baseline verify commands executed successfully. |
| T0.2 | Fix documentation drift | COMPLETED | 13bbf73 | Resolved doc drift in `README.md`, `ADR 0002`, and `ADR 0016` regarding login rate limiting, PostgreSQL skip-locked reservation status, and UI localStorage usage. |
| T1.1 | Write ADR 0021 and support matrix | COMPLETED | 5473574 | Created `ADR 0021` for portable reservation strategies, updated `ADR 0001` status, updated `docs/adr/README.md` index, and added Database Support Tiers table to `README.md`. |
| T1.2 | Real-database test harness with Testcontainers | COMPLETED | cd58d0f | Created `AbstractDatabaseIT` test harness with Testcontainers (PostgreSQL 16, MySQL 8.4, MariaDB 11, MSSQL, Oracle), `@DynamicPropertySource` configuration, and Gradle `-PdbMatrix` selection. Note: MySQL run fails as expected at this stage because vendor Flyway DDL migrations arrive in T1.5. |
| T1.3 | Capability probe and strategy configuration | COMPLETED | 9717be5 | Created `DbCapabilities` record, `DbCapabilityProbe`, `ReservationProperties` (`@ConfigurationProperties("inventory.reservation")`), `DbCapabilityInitializer` for startup logging/fail-fast validation, and table-driven unit tests. |
| T1.4 | Extract a ReservationAllocator port | COMPLETED | 53df88c | Extracted `ReservationAllocator` interface and `UnitPoolSkipLockedAllocator` implementation, added `V7__add_reservation_allocation_strategy.sql` migration, created `AllocatorSelector`, and updated `InventoryReservationService` with zero changes to public REST contracts or test behavior. |
| T1.5 | Vendor-aware Flyway migrations | COMPLETED | 628f030 | Moved PostgreSQL migrations to `db/migration/postgresql/`, authored vendor baselines for `mysql/`, `sqlserver/`, `oracle/`, `db2/`, added Flyway vendor dependencies, and updated `FlywayMigrationConfig` to dynamically resolve vendor location. |
| T1.6 | Dialect-backed parameterised DAO for SKIP LOCKED | COMPLETED | 57619ae | Created `ReservationUnitLockDao` using `JdbcTemplate`, updated all `QueryDialect` implementations with parameterised bind-parameter SQL for skip-locked queries, updated `UnitPoolSkipLockedAllocator` to use `ReservationUnitLockDao`, and updated dialect unit tests. |
| T1.7 | Flash-sale hardening of unit-pool path | COMPLETED | 259d5c4 | Hardened unit pool with READ COMMITTED isolation, per-SKU single refiller lock, grouped status count query, scheduled top-up job, shortened master row lock at claim, kill switch property (`inventory.reservation.kill-switch`), and `FlashSaleHardeningConcurrencyTest` benchmark. |
| T1.8 | Connection budget, bulkhead and admission control | COMPLETED | e042429 | Created `ReservationAdmissionFilter` with global (max 20) and per-SKU (max 10) semaphores, 200ms acquisition timeout, HTTP 429 Too Many Requests responses with Retry-After headers, `inventory.reservation.rejected_congested` metric, rate-limited logging, and unit tests. |
| T1.9 | CounterReservationAllocator basic mode | COMPLETED | a940733 | Implemented `CounterReservationAllocator`, atomic counter update methods in `InventoryRepository`, `CounterReservationAllocatorTest` with 20-thread concurrency test, and verified seamless strategy fallback. |
| T1.10 | Portable outbox claim | COMPLETED | 90b8971 | Removed native SKIP LOCKED query from `OutboxEventRepository`, created `OutboxClaimDao` with parameterised dialect queries, updated `OutboxRelayService`, and verified unit/integration tests pass. |
| T1.11 | Portable bulk upsert | COMPLETED | 8c10d5e | Added `getBulkUpsertItemSql()` to `QueryDialect` interface and implementations for PostgreSQL, MySQL, SQL Server, Oracle, and DB2 using parameterised MERGE/ON CONFLICT/ON DUPLICATE KEY statements, and updated `BulkDataImporter`. |
| T1.12 | Driver packaging and licence check | COMPLETED | 0e612ce | Audited JDBC driver licenses, documented Driver Packaging & Licensing Matrix in `README.md`, verified executable bootJar builds cleanly and stays under 120 MB budget (~115.9 MB). |
| T1.13 | Cross-database invariant test and CI matrix | COMPLETED | 8e5a4b2 | Created `CrossDatabaseInvariantTest` testing 5 database invariants, updated `.github/workflows/ci.yml` with certified database matrix and nightly supported database jobs, and verified all tests pass. |
| T2.1 | Backend update, search/filter, locations APIs | COMPLETED | 4447936 | Implemented `PUT /api/inventory/{sku}`, extended `GET /api/inventory` with search/location/lowStock/sort params using JPA Specification, added `LocationController` and DTOs, updated `SecurityConfig`, and added controller tests (including 403 and 409 cases). |
| T2.2 | UI foundation (API layer, types, errors, permissions) | COMPLETED | 28e1c2e | Created `api/` modules (`client.ts`, `types.ts`, `inventory.ts`, `suppliers.ts`, `purchaseOrders.ts`, `locations.ts`), error normalizer, QueryClientProvider, `useCan` hook, `Toast`, and `Modal` UI components with unit tests. |
| T2.3 | Add item form | COMPLETED | 33311c2 | Implemented "Add Item" button (gated by `useCan('inventory:create')`), `AddItemModal` with location dropdown & inline location creation, client/server validation handling, toast notification, and RTL tests. |
| T2.4 | Edit item, adjust stock and ledger drawer | COMPLETED | 9bfb2a5 | Implemented `ItemDrawer` with Details/Edit (PUT reorderThreshold & location), Adjust Stock (ADR 0014 taxonomy dropdown & negative stock guard), History tab, SKU-confirmation Delete dialog, 409 conflict handling with Reload button, and RTL tests for all tabs. |
| T2.5 | CSV import wizard | COMPLETED | 2fd85b0 | Implemented `CsvImportWizard` (gated by `useCan('inventory:import')`) with downloadable template, `xlsx` client-side preview & header validation, overwrite warning, multipart file upload to backend, downloadable error log, and RTL tests. |
| T2.6 | Suppliers and purchase-order creation | COMPLETED | b7b49d4 | Added Suppliers sub-tab & `NewSupplierModal`, `NewPoModal` supporting multi-line item PO creation with SKU dropdowns, role-gated Approve/Receive buttons, and RTL tests. |
| T2.7 | Inventory table server-side paging/search/filters | COMPLETED | ab8aa6e | Refactored `InventoryTable` for server-side pagination (25/50/100 page size), debounced search (`q`), location & low-stock filtering, column sorting, URL query string state sync, and RTL tests. |
| T2.8 | UI quality gates and build integrity | COMPLETED | aea9d9d | Removed `isIgnoreExitValue = true` from `buildWebUi` task, added `processResources` dependency on `buildWebUi`, untracked committed bundle assets in `.gitignore`, and added Playwright smoke test (`web-ui/e2e/inventory.spec.ts`). |
| RM-1 | Resolve database type correctly | COMPLETED | in-progress | Added `DatabaseType.fromProductName`, `caps.dialectType()`, mapped MariaDB to `mysql` vendor location in Flyway. |
| RM-2 | Remove silent PostgreSQL fallback | COMPLETED | in-progress | Removed native `@Query` `fetchAvailableUnitsForUpdate`, return `lockDao` result directly, optimized SKU lookups. |
| RM-3 | Multi-database test harness | COMPLETED | in-progress | Supported single database selection per `-PdbMatrix`, added Testcontainers, updated GitHub CI matrix. |
| RM-4 | Make COUNTER mode safe | COMPLETED | in-progress | Added `status = 'PENDING_PAYMENT'` transition gate, checked row counts, bounded `expire()` batch limit, added unit tests. |
| RM-5 | Rebuild admission control | COMPLETED | in-progress | Created `ReservationAdmission` component with per-SKU semaphores, integrated into `reserveStock`, deleted filter. |
| RM-6 | Top-up job and lock hold fixes | COMPLETED | in-progress | Processed top-up per SKU in short transactions, used `ReentrantLock` per SKU, configured Hibernate UTC timezone. |
| RM-7 | Finish missing items | COMPLETED | in-progress | Set Oracle/DB2 drivers to `compileOnly`, added Playwright configuration & package.json scripts. |
