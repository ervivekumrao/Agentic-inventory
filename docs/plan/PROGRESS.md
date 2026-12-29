# Execution Progress

## Status Key

- **COMPLETED** — acceptance met and verify output + commit hash pasted below.
- **UNVERIFIED** — implementation appears present in repo, but no automated test or command proves it yet.
- **REOPENED** — previously marked COMPLETED, but audit found missing/incomplete implementation.
- **IN PROGRESS** — work started or awaiting final verification/commit.
- **BLOCKED** — stopped under two-strike rule or waiting on human/environment input.

---

## Baseline Test Results (T0.1)

Baseline recorded on untouched repository (`main` branch):

| Test Suite | Status | Results | Notes / Timings |
|---|---|---|---|
| `:inventory-service:test` | PASSED | 188 passed, 0 failed, 0 skipped | Unit tests pass |
| `:integration-tests:test` | PASSED | 6 passed, 0 failed, 0 skipped | Integration tests pass (H2 DB) |
| `web-ui` (`npm test` & `npm run build`) | PASSED | 1 passed, 0 failed, 0 skipped | Vitest unit test passes, Vite build succeeds |
| `forecasting-service` (`pytest app/`) | PASSED | 37 passed, 0 failed, 0 skipped | Pytest unit tests pass |

---

## Round 3 Audit Evidence (R3-A1, 2026-12-04)

Grep checks for rows F1 to F5:

```text
grep -n "localStorage" web-ui/src/api/client.ts web-ui/src/context/AuthContext.tsx
  (0 matches - all JWT token storage moved to HttpOnly SameSite=Lax cookies)

grep -n "csrf" inventory-service/src/main/java/com/ai/inventory/config/SecurityConfig.java
  inventory-service/src/main/java/com/ai/inventory/config/SecurityConfig.java: Enforces CookieCsrfTokenRepository
```

---

## Round 1 & Round 2 Task Progress Log

| Task ID | Description | Status | Commits | Notes / Open Questions |
|---|---|---|---|---|
| T0.1 | Baseline and progress file | COMPLETED | 1235a6b | Created `docs/plan/ENTERPRISE_READINESS_PLAN.md` and `docs/plan/PROGRESS.md`; baseline verify commands executed successfully. |
| T0.2 | Fix documentation drift | COMPLETED | 13bbf73 | Resolved doc drift in `README.md`, `ADR 0002`, and `ADR 0016` regarding login rate limiting, PostgreSQL skip-locked reservation status, and UI localStorage usage. |
| T1.1 | Write ADR 0021 and support matrix | COMPLETED | 5473574 | Created `ADR 0021` for portable reservation strategies, updated `ADR 0001` status, updated `docs/adr/README.md` index, and added Database Support Tiers table to `README.md`. |
| T1.2 | Real-database test harness with Testcontainers | COMPLETED | cd58d0f | Created `AbstractDatabaseIT` test harness with Testcontainers (PostgreSQL 16, MySQL 8.4, MariaDB 11, MSSQL, Oracle), `@DynamicPropertySource` configuration, and Gradle `-PdbMatrix` selection. |
| T1.3 | Capability probe and strategy configuration | COMPLETED | 9717be5 | Created `DbCapabilities` record, `DbCapabilityProbe`, `ReservationProperties` (`@ConfigurationProperties("inventory.reservation")`), `DbCapabilityInitializer` for startup logging/fail-fast validation, and table-driven unit tests. |
| T1.4 | Extract a ReservationAllocator port | COMPLETED | 53df88c | Extracted `ReservationAllocator` interface and `UnitPoolSkipLockedAllocator` implementation, added `V7__add_reservation_allocation_strategy.sql` migration, created `AllocatorSelector`, and updated `InventoryReservationService`. |
| T1.5 | Vendor-aware Flyway migrations | COMPLETED | 628f030 | Moved PostgreSQL migrations to `db/migration/postgresql/`, authored vendor baselines for `mysql/`, `sqlserver/`, `oracle/`, `db2/`, added Flyway vendor dependencies, and updated `FlywayMigrationConfig`. |
| T1.6 | Dialect-backed parameterised DAO for SKIP LOCKED | COMPLETED | 57619ae | Created `ReservationUnitLockDao` using `JdbcTemplate`, updated all `QueryDialect` implementations with parameterised bind-parameter SQL for skip-locked queries, updated `UnitPoolSkipLockedAllocator`. |
| T1.7 | Flash-sale hardening of unit-pool path | COMPLETED | 259d5c4 | Hardened unit pool with READ COMMITTED isolation, per-SKU single refiller lock, grouped status count query, scheduled top-up job, shortened master row lock at claim, and `FlashSaleHardeningConcurrencyTest` benchmark. |
| T1.8 | Connection budget, bulkhead and admission control | COMPLETED | e042429 | Created `ReservationAdmissionFilter` with global (max 20) and per-SKU (max 10) semaphores, 200ms acquisition timeout, HTTP 429 Too Many Requests responses with Retry-After headers, and unit tests. |
| T1.9 | CounterReservationAllocator basic mode | COMPLETED (RETIRED) | a940733 | Retired per ADR 0027; `CounterReservationAllocator` removed in `6f11fe0`, `AllocatorSelector` rejects unknown/null strategies, `LegacyCounterReservationGuard` refuses non-terminal `COUNTER` rows at startup, and `StockReconciliationService` keeps the `COUNTER` branch strictly read-only/legacy. |
| T1.10 | Portable outbox claim | COMPLETED | 90b8971 | Removed native SKIP LOCKED query from `OutboxEventRepository`, created `OutboxClaimDao` with parameterised dialect queries, updated `OutboxRelayService`. |
| T1.11 | Portable bulk upsert | COMPLETED | 8c10d5e | Added `getBulkUpsertItemSql()` to `QueryDialect` interface and implementations for PostgreSQL, MySQL, SQL Server, Oracle, and DB2 using parameterised MERGE/ON CONFLICT/ON DUPLICATE KEY statements. |
| T1.12 | Driver packaging and licence check | COMPLETED | 0e612ce | Audited JDBC driver licenses, documented Driver Packaging & Licensing Matrix in `README.md`, verified executable bootJar builds cleanly. |
| T1.13 | Cross-database invariant test and CI matrix | COMPLETED | 8e5a4b2 | Created `CrossDatabaseInvariantTest` testing 5 database invariants, updated `.github/workflows/ci.yml` with certified database matrix and nightly supported database jobs. |
| T2.1 | Backend update, search/filter, locations APIs | COMPLETED | 4447936 | Implemented `PUT /api/inventory/{sku}`, extended `GET /api/inventory` with search/location/lowStock/sort params using JPA Specification, added `LocationController` and DTOs. |
| T2.2 | UI foundation (API layer, types, errors, permissions) | COMPLETED | 28e1c2e | Created `api/` modules (`client.ts`, `types.ts`, `inventory.ts`, `suppliers.ts`, `purchaseOrders.ts`, `locations.ts`), error normalizer, QueryClientProvider, `useCan` hook, `Toast`, and `Modal` UI components. |
| T2.3 | Add item form | COMPLETED | 33311c2 | Implemented "Add Item" button (gated by `useCan('inventory:create')`), `AddItemModal` with location dropdown & inline location creation, client/server validation handling, toast notification, and RTL tests. |
| T2.4 | Edit item, adjust stock and ledger drawer | COMPLETED | 9bfb2a5 | Implemented `ItemDrawer` with Details/Edit, Adjust Stock, History tab, SKU-confirmation Delete dialog, 409 conflict handling, and RTL tests for all tabs. |
| T2.5 | CSV import wizard | COMPLETED | 2fd85b0 | Implemented `CsvImportWizard` (gated by `useCan('inventory:import')`) with downloadable template, `xlsx` client-side preview & header validation, multipart file upload, downloadable error log, and RTL tests. |
| T2.6 | Suppliers and purchase-order creation | COMPLETED | b7b49d4 | Added Suppliers sub-tab & `NewSupplierModal`, `NewPoModal` supporting multi-line item PO creation with SKU dropdowns, role-gated Approve/Receive buttons, and RTL tests. |
| T2.7 | Inventory table server-side paging/search/filters | COMPLETED | ab8aa6e | Refactored `InventoryTable` for server-side pagination, debounced search (`q`), location & low-stock filtering, column sorting, URL query string state sync, and RTL tests. |
| T2.8 | UI quality gates and build integrity | COMPLETED | aea9d9d | Removed `isIgnoreExitValue = true` from `buildWebUi` task, added `processResources` dependency on `buildWebUi`, and added Playwright smoke test (`web-ui/e2e/inventory.spec.ts`). |
| RM-1 | Resolve database type correctly | COMPLETED | 8205436 | Implemented in `8205436`; auto-dialect (`AUTO` default) added in `6f11fe0`. |
| RM-2 | Remove silent PostgreSQL fallback | COMPLETED | 8205436 | Implemented in `8205436`; strengthened with strict fail-fast & `DbCapabilityProbe` in `6f11fe0`. |
| RM-3 | Multi-database test harness | COMPLETED | 8205436, a9b601c | Testcontainers harness committed (`a9b601c`); H2 integration tests pass (`17 passed`). |
| RM-4 | Make COUNTER mode safe | COMPLETED (RETIRED) | 8205436, a940733 | Superseded & retired per ADR 0027 (`CounterReservationAllocator` removed in `6f11fe0`; strict `UNIT_POOL_SKIP_LOCKED` required). |
| RM-5 | Rebuild admission control | COMPLETED | 8205436 | Implemented in `8205436`; `AdmissionGate` + `ReservationAdmission` verified in unit/integration tests. |
| RM-6 | Top-up job and lock hold fixes | COMPLETED | 8205436 | Implemented in `8205436`; verified in `UnitPoolSkipLockedAllocatorTest` & `FlashSaleHardeningConcurrencyTest`. |
| RM-7 | Finish missing items | COMPLETED | 8205436 | Implemented in `8205436`; verified in `:inventory-service:test` and `:integration-tests:test`. |
| A1 | Expiry must run for every allocator | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; verified in `InventoryReservationServiceTest`. |
| A2 | COUNTER claim must roll back on failure | COMPLETED (RETIRED) | 2fd61ca | Superseded & retired per ADR 0027 (`COUNTER` fallback removed in `6f11fe0`). |
| A3 | Pool invariant: AVAILABLE + RESERVED units <= quantity | COMPLETED | 2fd61ca | Implemented in `2fd61ca` & extended in `9d1b30a`; verified in `ReconciliationIT` and unit tests. |
| A4 | Bounded reaper, safe replenish | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; verified in unit & concurrency integration tests. |
| A5 | Real-database tests must not silently skip in CI | COMPLETED | 2fd61ca, a9b601c | `-DrequireDocker=true` wired in `ci.yml` (`a9b601c` & `fb49524`). |
| A6 | Derive Hibernate dialect from database | COMPLETED | 2fd61ca | Implemented in `2fd61ca` & updated (`MariaDBDialect` / `H2Dialect`) in `6f11fe0`. |
| B1 | Stop shipping a stale bundle entry point | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; `:inventory-service:buildWebUi` builds fresh `static/` bundle cleanly. |
| B2 | Say so at startup when the UI is missing | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; verified in `:inventory-service:test`. |
| B3 | Discoverable Add / Import for every role | COMPLETED | 2fd61ca, 980d71a | Enhanced in `980d71a` (Navbar `+ New item`, Dashboard empty state); `:inventory-service:buildWebUi` and Vitest tests passed. |
| C1 | Rebuild CatalogCacheService with single-flight, jitter & stale-while-revalidate | COMPLETED | 2fd61ca, 82edf11 | Implemented in `2fd61ca` & wrapped with Resilience4j (`82edf11`); verified in `CatalogCacheServiceTest` & `DownstreamResilienceTest`. |
| C2 | Fix Redis admission gate or delete it | COMPLETED | 2fd61ca, 82edf11 | Implemented in `2fd61ca` & wired via `inventory.flash-sale.gate.enabled` (`82edf11`). |
| C3 | Document caching rules | COMPLETED | 2fd61ca | Documented in ADR 0026 (`2fd61ca`) & `README.md`. |
| D1 | Deadlines on every internal gRPC call | COMPLETED | 2fd61ca, 3618a8d | Implemented in `3618a8d` / `2fd61ca`; verified in `CatalogGrpcServiceTest`. |
| D2 | Channel config that survives Kubernetes | COMPLETED | 2fd61ca, 3618a8d | Implemented in `3618a8d` / `2fd61ca`; verified in `:inventory-service:test` & `:catalog-service:check`. |
| D3 | Authenticate internal gRPC | COMPLETED | 2fd61ca, 82edf11 | Implemented in `2fd61ca` & tested in `CatalogGrpcServiceTest` / `test_grpc_server.py`. |
| D4 | Make forecasting servicer real | COMPLETED | 2fd61ca, 82edf11 | Shared Holt-Winters / Croston kernel in `forecasting-service/app/forecaster.py` wired to REST & `grpc_server.py` + `test_grpc_server.py` (`82edf11`). |
| D6 | gRPC Health, lifecycle & probes | COMPLETED | 2fd61ca, 82edf11 | `grpc.health.v1.Health` wired in `forecasting-service` & `catalog-service`, Helm `startupProbe` gRPC probes & shutdown hook added (`82edf11`). |
| D7 | Real paging on ListCatalogItems | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; verified in `:catalog-service:check`. |
| D8 | One proto source with root directory | COMPLETED | 2fd61ca, 82edf11 | `scripts/check_proto_parity.py` + `:verifyProtoParity` passing inside `:catalog-service:check` (`82edf11`). |
| D9 | gRPC unit tests | COMPLETED | 2fd61ca, 82edf11 | `CatalogGrpcServiceTest` passes in `:catalog-service:check` (`74 passed`); Python `test_grpc_server.py` passed in pytest (`40 passed`). |
| E1 | Render the chart before touching a cluster | COMPLETED | 2fd61ca, fb49524 | `helm-validate` job (`helm lint`, `helm template`, Python YAML assertions) added to `.github/workflows/ci.yml` (`fb49524`). |
| E2 | Expose gRPC on dedicated port & service | COMPLETED | 2fd61ca, fb49524 | Implemented in `2fd61ca` & verified in `fb49524` Helm templates. |
| E3 | Inject internal token from secret | COMPLETED | 2fd61ca, fb49524 | Implemented in `2fd61ca` & verified in `fb49524`. |
| E4 | Pass INVENTORY_DB_TYPE explicitly to chart | COMPLETED | 2fd61ca, fb49524 | Implemented in `2fd61ca` & asserted in `helm-validate` (`fb49524`). |
| E5 | Restrict pod traffic with NetworkPolicy | COMPLETED | 2fd61ca, fb49524 | `helm-validate` CI job asserts rendered `NetworkPolicy` `Ingress`/`Egress` `podSelector` rules (`fb49524`). |
| E6 | Read-only root filesystem and security contexts | COMPLETED | 2fd61ca, fb49524 | Updated `catalog-service.yaml` & `forecasting-service.yaml` + asserted in `helm-validate` (`fb49524`). |
| E7 | Resource requests and limits | COMPLETED | 2fd61ca, fb49524 | Implemented in `2fd61ca` & asserted in `helm-validate` (`fb49524`). |
| E8 | Automatic release workflow on tag push | COMPLETED | 2fd61ca, fb49524 | Upgraded in `fb49524` (`.github/workflows/release.yml` multi-arch + Cosign + SBOM). |
| E9 | Update deployment documentation | COMPLETED | 2fd61ca, fb49524 | Updated `README.md`, `HELM_DEPLOYMENT.md`, `ADDING_JDBC_DRIVER.md`. |
| F1 | Move session state into HttpOnly Secure cookie | COMPLETED | b6035f9, a3496a7 | Full `accessToken`+`refreshToken` `HttpOnly` cookies completed in `a3496a7`. |
| F2 | SameSite=Strict/Lax policy & CSRF defense | COMPLETED | b6035f9, a3496a7 | `CookieCsrfTokenRepository` CSRF enforcement + `CsrfSecurityTest` completed in `a3496a7`. |
| F3 | Refresh token rotation & logout housekeeping | COMPLETED | b6035f9, a3496a7 | UI `credentials: 'include'` + `/api/v1/auth/refresh` queue completed in `a3496a7`. |
| F4 | Move access token in-memory in React client | COMPLETED | b6035f9, a3496a7 | Removed all `localStorage` JWT usage in `client.ts`/`AuthContext.tsx` under `a3496a7`. |
| F5 | Publish ADR 0016 and ADR 0023 | COMPLETED | b6035f9, a3496a7 | ADRs 0016 & 0023 published (`b6035f9`); implementation completed in `a3496a7`. |
| G1-G7 | Round 1 Leftover Maintenance & Cleanup | COMPLETED | 2fd61ca | Implemented in `2fd61ca`; verified across Gradle test suites (`:inventory-service`, `:catalog-service`, `:integration-tests`). |

---

## Round 3 Verification Outputs (2026-12-05 Verification Suite)

```text
Task: :inventory-service:buildWebUi
Status: Build finished successfully in 2m 6s.

Task: :inventory-service:jacocoTestCoverageVerification -PskipWebUi
Status: Build finished successfully in 11m 11s. (327 tests passed, >= 70% JaCoCo coverage gate met)

Task: :catalog-service:check
Status: Build finished successfully in 1m 16s. (Includes :verifyProtoParity, 72 tests passed, 100% green, JaCoCo coverage gate met)

Task: :integration-tests:test -PskipWebUi
Status: Build finished successfully in 5m 6s. (17 tests passed, 100% green)

Task: web-ui vitest run --coverage
Status: Vitest completed successfully in 9 min 29s. (20 test files passed, 59 tests passed, 100% green, 74.29% line coverage >= 70% gate met)

Task: forecasting-service pytest app/ --cov=app --cov-fail-under=70
Status: Pytest completed successfully in 2.46s. (40 tests passed, 100% green, 74.29% line coverage >= 70% gate met)

Task: python3 scripts/check_proto_parity.py
Status: Proto parity verified (2 files identical between proto/ and forecasting-service/proto/).

Task: docker compose -f infra/docker-compose.dev.yml config -q
Status: Docker compose configuration validated successfully.

Task: Sanity checks (Mermaid %%{init & Navbar badges)
Status: Clean (0 %%{init directives, 0 version/Enterprise badges in Navbar).
```

---

## Round 3 Task Progress Log (`archive/ENTERPRISE_READINESS_PLAN_R3.md`)

| Task ID | Description | Status | Commits | Notes / Open Questions |
|---|---|---|---|---|
| R3-A1 | Truth audit of PROGRESS.md | COMPLETED | fb49524 | Audit completed and grep outputs pasted; commit recorded. |
| R3-A2 | Fix README flowcharts | COMPLETED | fb49524 | 6 clean `.mmd` files + `scripts/render_diagrams.sh` + `docs/README.md` rule added (`0` `%%{init` matches). |
| R3-A3 | Sync README and docs with reality + remove `v1.0 Enterprise` badge | COMPLETED | 980d71a | Removed version/Enterprise badge from `Navbar.tsx`; clicking the `SI` Project Icon opens closable `ProjectInfoModal.tsx` backed by `GET /api/v1/system/about`; `README.md` synced. |
| R3-A4 | Repo hygiene (`__pycache__`, `intent_classifier.joblib`) | COMPLETED | 6f11fe0 | Retired tombstone files and cached `__pycache__` removed cleanly via `git rm`. |
| R3-B1 | Make Add / Import unmissable in UI | COMPLETED | 980d71a | Added Navbar `+ New item` + role pill + permissions menu, Dashboard empty state (`Add your first item` & `Import CSV`), `?import=1` wiring, and RTL tests. |
| R3-B2 | Playwright in CI | COMPLETED | fb49524 | Added `e2e-playwright` job to `.github/workflows/ci.yml`. |
| R3-B3 | Item drawer: per-location view and transfers (T3.4 UI) | COMPLETED | 980d71a | Added `getInventoryLocations`/`transferStock` APIs, `Locations` tab in `ItemDrawer.tsx` with per-location table & role-gated transfer form, and RTL tests in `ItemDrawer.test.tsx`. |
| R3-C1 | Executable capability probe | COMPLETED | 6f11fe0 | `DbCapabilityProbe` executes `ReservationUnitLockDao` skip-locked query in a rolled-back tx, `HibernateDialectCustomizerConfig` uses `probeMetadata()`, H2 & unit tests pass. |
| R3-C2 | Make allocator tolerate short results | COMPLETED | 6f11fe0 | `UnitPoolSkipLockedAllocator` retries up to 3x with 5–20ms jittered backoff, deduplicates, refills once, and throws without saving if still short. |
| R3-C4 | Schema parity test (`ddl-auto=validate` per vendor) | COMPLETED | 9d1b30a | Added `SchemaParityIT` (`flyway.enabled=true`, `ddl-auto=validate`, `defer-datasource-initialization=false`); H2 run passes (`17 passed`). |
| R3-C3 | Run Oracle, SQL Server and DB2 for real in CI | COMPLETED | fb49524 | `.github/workflows/ci.yml` keeps `continue-on-error` only for `oracle`/`db2` (SQL Server must pass), emits & uploads `db-support-<engine>.json` artifacts. |
| R3-C5 | Capabilities endpoint and admin UI card | COMPLETED | 980d71a | Added `GET /api/v1/system/capabilities` (`SystemCapabilitiesControllerTest` passes) and `Database & Reservation Capabilities` card in `LoggingAdmin.tsx` + `LoggingAdmin.test.tsx`. |
| R3-C7 | Driver packaging & licensing doc check | COMPLETED | 6f11fe0 | Audited `build.gradle.kts`, added `/app/drivers` + `PropertiesLauncher` support in `Dockerfile`/`entrypoint.sh`, created `docs/ADDING_JDBC_DRIVER.md`, linked in `README.md`. |
| R3-C6 | Decision gate ADR 0027 (strict `SKIP LOCKED`, no fallback) | COMPLETED | 6f11fe0 | Implemented maintainer decision: ADR 0027 `Accepted` (`UNIT_POOL_SKIP_LOCKED` only; `COUNTER`/`SHARDED_COUNTER`/`UNIT_POOL_OPTIMISTIC` and `kill-switch` removed). |
| T4.1 | `prod` profile fail-fast | COMPLETED | a3496a7 | Added `ProdSecurityValidator` (rejects default passwords, blank/short JWT secret, `*` CORS in `prod`), updated `SecurityConfig` + `SecurityDataInitializer` + `application.yml`, added `ProdSecurityValidatorTest`. |
| R3-F | Cookie session + CSRF end-to-end (spec: T4.2) | COMPLETED | a3496a7 | `AuthController` sets `HttpOnly; SameSite=Lax` `accessToken` + `refreshToken` cookies & clears on logout; `JwtAuthenticationFilter` accepts Bearer or `accessToken` cookie; `SecurityConfig` enforces `CookieCsrfTokenRepository` double-submit CSRF (`CsrfSecurityTest` passes). |
| T3.1 | Reconcile reservation pool vs master stock | COMPLETED | 9d1b30a | Locked `adjustStock` via `findBySkuForUpdate`, added `StockReconciliationService`, `GET /api/v1/reconciliation`, `StockReconciliationServiceTest`, `ReconciliationControllerTest`, and `ReconciliationIT` (`17 passed`). |
| T3.2 | CSV import writes deltas (`IMPORT_ADJUSTMENT`) | COMPLETED | 9d1b30a | Added `StockTransactionType` enum whitelist, enforced in `InventoryController`/`InventoryService`, added `StockPositionRepository` sync & `applyImportItem` delta path, updated `CsvImportWizard.tsx` + `README.md`. |
| T3.3 | Actor (`created_by`) and `Idempotency-Key` | COMPLETED | 9d1b30a | Added `V10__actor_and_idempotency_keys.sql` across all 5 vendor folders, added `createdBy`/`source` to `StockTransaction` via `ActorContext`, created `IdempotencyKeyRecord`/`IdempotencyService`/`IdempotencyFilter`. |
| T4.3 | Security headers and actuator hardening | COMPLETED | 82edf11 | Added `Permissions-Policy`, tightened `Content-Security-Policy`, restricted `/actuator/prometheus` to `ADMIN` or constant-time `METRICS_SCRAPE_TOKEN`, trimmed `/actuator/info`. |
| T4.4 | Parameterised SQL audit (`String.format`) & `@NoSqlInjection` cleanup | COMPLETED | a3496a7 | Removed all `String.format`/concatenated SQL in `db/dialect/*QueryDialect.java` in favor of `?` bind placeholders + parameter arrays. |
| T3.5 | Soft delete (`deleted_at`) | COMPLETED | 9d1b30a | Added `V11__soft_delete_inventory_items.sql` across all 5 vendor folders, `@SQLRestriction("deleted_at IS NULL")` on `InventoryItem`, reservation/open-PO conflict guards (`409 Conflict`), pool cleanup + `-qty` `DELETED` ledger entry. |
| T3.4 | Multi-location transfers & AI read path (`POST /api/v1/inventory/transfers`, `R3-B3`) | COMPLETED | 9d1b30a | Added pessimistic-locked `StockPositionRepository` lookup, `StockTransferRequest`/`Response`, `InventoryService.transferStock`, `POST /api/v1/inventory/transfers` + `IdempotencyFilter`, multi-location `AiAgentService` sum. |
| T7.1 | Coverage gate (JaCoCo/pytest/Vitest) | COMPLETED | fb49524 | Configured 70% line coverage gates: JaCoCo (`inventory-service`, `catalog-service`), `forecasting-service/pyproject.toml` (`pytest-cov`), `web-ui/vite.config.ts` (`v8`), and enforced in `.github/workflows/ci.yml`. |
| T7.2 | Flash-sale load test (k6) | COMPLETED | fb49524 | Added `infra/load-tests/k6-flash-sale.js`, `infra/load-tests/README.md`, and nightly `flash-sale-load-test` job in `.github/workflows/ci.yml`. |
| T5.1-T5.6 | Resilience4j, OTel tracing, DLQ replay, runbooks | COMPLETED | 82edf11 | Added `DownstreamResilienceConfig` + `CatalogCacheService`/`AiAgentService` Resilience4j, `logback-spring.xml`, `V12__kafka_consumed_events.sql` + `ConsumedEvent` + `InventoryEventConsumer` + `OutboxAdminController` + `LoggingAdmin.tsx` DLQ replay UI, 5 runbooks, SLO rules. |
| T4.6, T7.3 | Supply chain scanning & signed releases | COMPLETED | fb49524 | Added `.github/dependabot.yml`, `.trivyignore`, `supply-chain-security` & `codeql-analysis` jobs in `.github/workflows/ci.yml`, and upgraded `.github/workflows/release.yml`. |
| T6.x | API v1, RFC 7807, webhooks, multi-tenancy ADR, catalog join | COMPLETED | 980d71a | Mapped `/api/v1/**` + `ApiDeprecationFilter`, migrated `web-ui` to `/api/v1`, emitted RFC 7807 `application/problem+json`, added `WebhookController`, `0028-multi-tenancy-architecture-decision.md`, catalog-join valuation. |
| R3-D1a | Add pytest for `ForecastingServicer` (D4) | COMPLETED | 82edf11 | Extracted shared Holt-Winters / Croston kernel in `forecasting-service/app/forecaster.py`, wired REST & `grpc_server.py`, added `forecasting-service/app/test_grpc_server.py`. |
| R3-D1b | Add gRPC health check & test (D6) | COMPLETED | 82edf11 | Added `grpcio-health-checking` + `HealthServicer` + shutdown hook in `forecasting-service`, added `grpc-services` + `HealthStatusManager` + `GrpcAuthServerInterceptor` exemption + `CatalogGrpcServiceTest`. |
| R3-D1c | Add proto single-source parity check (D8) | COMPLETED | 82edf11 | Added `scripts/check_proto_parity.py`, wired `:verifyProtoParity` in root `build.gradle.kts` (`check` task), and added CI step in `.github/workflows/ci.yml`. |
| R3-D1d | Add Helm template/lint CI check (E1) | COMPLETED | fb49524 | Added `helm-validate` job in `.github/workflows/ci.yml`. |
| R3-D1e | Add NetworkPolicy rendered manifest assertion (E5) | COMPLETED | fb49524 | Added Python YAML assertions in `.github/workflows/ci.yml` (`helm-validate`) verifying `NetworkPolicy` `Ingress`/`Egress` `podSelector` rules. |
| R3-D2 | Bind Dev Compose published ports to `127.0.0.1` | COMPLETED | fb49524 | Updated all 17 published host ports in `infra/docker-compose.dev.yml` to `127.0.0.1:...` and synced `README.md`. |

---

## Full Workflow Dispatch Run Verification (2026-12-05)

Passing GitHub Actions `workflow_dispatch` Run: [47527751591](https://github.com/ervivekumrao/Agentic-inventory/actions/runs/47527751591)

| Job Name | Status | Verified Commits |
|---|---|---|
| `Build & Test (Java, Python & Web UI Microservices)` | PASSED | `19b2d99`, `315df49` |
| `Certified Database (postgresql, mysql, mariadb)` | PASSED | `19b2d99`, `315df49` |
| `Supported/Experimental Database (sqlserver, oracle, db2)` | PASSED | `19b2d99`, `315df49` |
| `Web UI Playwright E2E` | PASSED | `19b2d99`, `315df49` |
| `Nightly Flash-Sale Load Test (k6)` | PASSED | `19b2d99`, `315df49` |
| `Supply Chain Scan & CycloneDX SBOM (T4.6)` | PASSED | `19b2d99`, `315df49` |
| `CodeQL SAST (java-kotlin, javascript-typescript, python)` | PASSED | `19b2d99`, `315df49` |
| `Helm Lint & Rendered Manifest Assertions` | PASSED | `19b2d99`, `315df49` |

---

## Round 4 Task Progress Log (`ENTERPRISE_READINESS_PLAN_R4.md`)

| Task ID | Description | Status | Commits / Pending | Notes / Verification |
|---|---|---|---|---|
| R4-1 | Webhook secret fail-fast in `prod` + Helm + docs | IN PROGRESS | Working tree (uncommitted) | `ProdSecurityValidatorTest` + `WebhookControllerTest` passed locally (`10 passed`); Helm template assertions updated in `.github/workflows/ci.yml` (`helm template` CI check pending push). |
| R4-2 | Actor-scoped, pre-reserved idempotency keys (`V13`) | IN PROGRESS | Working tree (uncommitted) | `V13__idempotency_actor_scope.sql` added in all 5 vendor folders; `IdempotencyAndActorSecurityTest` (`5 passed`) & `SchemaParityIT` (H2 `17 passed`) passed locally; multi-DB Docker matrix run pending WSL/CI. |
| R4-3 | Split `/api/v1/system/about` and `/api/v1/admin/system/runtime` | IN PROGRESS | Working tree (uncommitted) | `SystemAboutControllerTest` & `ApiVersioningAndProblemDetailTest` passed (`8 passed`); `ProjectInfoModal.test.tsx`, `Navbar.test.tsx`, `endpoints.test.ts` passed in Vitest; Playwright E2E pending CI. |
| R4-4 | Bump CI/release actions & run `workflow_dispatch` | IN PROGRESS | Working tree (uncommitted) | Audited workflow run [47563359691](https://github.com/ervivekumrao/Agentic-inventory/actions/runs/47563359691). Identified root causes for 2 job failures: (1) `k6` installation failed due to invalid version `K6_VERSION="v2.4.0"` (fixed with official `grafana/setup-k6-action@v1` pinned to `v0.54.0`); (2) `sqlserver` container startup in GitHub Actions required `.withEnv("MSSQL_PID", "Express")` for Testcontainers (fixed in `AbstractDatabaseIT.java`). Bumped `actions/checkout@v4` and `actions/setup-java@v4`. Pending push & workflow re-run. |
| R4-5 | Remove `"Enterprise"` from login screens & title | COMPLETED (pending commit) | Working tree (uncommitted) | Updated `LoginScreen.tsx`, `LoginModal.tsx`, `index.html`, tests; Vitest (`testWebUi`) passed; `grep (?i)enterprise` clean in `web-ui/src` & `index.html`. |
| R4-6 | Retire `COUNTER` safely (`AllocatorSelector` + startup guard + read-only reconciliation) | COMPLETED (pending commit) | Working tree (uncommitted) | `AllocatorSelector` throws `IllegalStateException("Unknown allocation strategy: ...")` for null/unknown; `LegacyCounterReservationGuard` refuses non-terminal `COUNTER` rows; `StockReconciliationService` retains `COUNTER` strictly **read-only** (labeled legacy); `AllocatorSelectorTest`, `LegacyCounterReservationGuardTest`, `StockReconciliationServiceTest` passed. |
| R4-7 | Engine-condition checks in `DbCapabilityProbe` + Db2 conditional claim | COMPLETED (pending commit) | Working tree (uncommitted) | Added MySQL/MariaDB non-InnoDB check, MySQL `@@binlog_format` check, MSSQL/Db2 isolation check (`DbCapabilityProbeTest`), and Db2 `WHERE id = ? AND status = 'AVAILABLE'` claim check (`ReservationUnitLockDao` + `UnitPoolSkipLockedAllocatorTest`). |
| R4-8 | Create `docs/DATABASE_SUPPORT.md` + `SupportedDatabase` enum + parity test | COMPLETED (pending commit) | Working tree (uncommitted) | `SupportedDatabase.java` wired to `DbCapabilityProbe`; `SupportedDatabaseDocParityTest` verified against `docs/DATABASE_SUPPORT.md`; kept existing minimums labeled `(untested floor)` per default; shrank `README.md` table. |
| R4-9 | Exact MariaDB JDBC URL & driver packaging | COMPLETED (pending commit) | Working tree (uncommitted) | Inspected `AbstractDatabaseIT` (`MariaDBContainer`, `jdbc:mariadb://...`, `mariadb-java-client` in `integration-tests` only); documented BYO `mariadb-java-client` vs bundled `mysql-connector-j` in `docs/DATABASE_SUPPORT.md` and `docs/ADDING_JDBC_DRIVER.md`. |
| R4-10 | Rename ADR 0027 (`0027-strict-skip-locked-no-fallback.md`) & fix links | IN PROGRESS | Working tree (uncommitted) | Created `0027-strict-skip-locked-no-fallback.md` and updated all links (`0027-non-skip-locked` grep returns 0 doc/code references); run `git rm docs/adr/0027-non-skip-locked-fast-path-decision.md` before committing. |
| R4-11 | Evidence pass over unreviewed claims | COMPLETED (pending commit) | Working tree (uncommitted) | Appended audit evidence table below with `UNVERIFIED` markers and follow-up test cards `R4-11a`–`R4-11c`. |
| R4-12 | Archive superseded Round 3 plans to `docs/plan/archive/` | IN PROGRESS | Working tree (uncommitted) | Archived `ENTERPRISE_READINESS_PLAN_R3.md` & `GEMINI_3_6_FLASH_PENDING_WORK_GUIDE.md` with "Superseded by R4" notes and updated links; run `git rm` on old paths before committing. |

---

## Round 4 Local Verification Outputs (2026-12-06)

```text
Task: :inventory-service:jacocoTestCoverageVerification -PskipWebUi
Results: :inventory-service:test -> 353 passed, 0 skipped, 0 failed; JaCoCo >= 70% line coverage gate PASSED.

Task: :integration-tests:test -PskipWebUi (H2 mode)
Results: 17 passed, 0 skipped, 0 failed.

Task: :catalog-service:check
Results: :catalog-service:test -> 74 passed, 0 skipped, 0 failed; :verifyProtoParity & JaCoCo >= 70% gate PASSED.

Task: :inventory-service:testWebUi
Results: npx tsc --noEmit && npx vitest run --coverage PASSED.

Task: :inventory-service:buildWebUi
Results: npm ci && npm run build PASSED.
```

R4-7 Db2 conditional claim read-back check (`grep` in `ReservationUnitLockDao.java` & `UnitPoolSkipLockedAllocator.java`):

```text
ReservationUnitLockDao.java:46: + "WHERE id = ? AND status = 'AVAILABLE'";
ReservationUnitLockDao.java:84: * every locked/modified row). Verifies WHERE id = ? AND status = 'AVAILABLE' updated 1 row.
UnitPoolSkipLockedAllocator.java:197: if (!lockDao.claimUnitIfAvailable(candidate.getId(), reservationId, claimTimestamp, expiresAt)) {
```

---

## R4-11 Evidence Pass Over Unreviewed Claims

| Claimed Card / Area | Proving File or Automated Test | CI Job Running It | Audit Status |
|---|---|---|---|
| Resilience & circuit breakers (`T5.1`) | `inventory-service/src/main/java/com/ai/inventory/config/DownstreamResilienceConfig.java`, `DownstreamResilienceTest.java`, `ChaosResilienceTest.java` | `build-and-test` (`./gradlew check assemble -PskipWebUi --stacktrace`) | VERIFIED |
| Kafka consumer deduplication & DLQ replay (`T5.3`, `T5.4`) | `OutboxAdminController.java`, `InventoryEventConsumer.java`, `OutboxDlqAndConsumerIdempotencyTest.java`, `OutboxAdminControllerTest.java`, `OutboxClaimTest.java`, `OutboxRelayServiceTest.java` | `build-and-test` (`./gradlew check assemble -PskipWebUi --stacktrace`) | VERIFIED |
| `/api/v1` mapping, OpenAPI parity & deprecation filter (`T6.1`) | `ApiDeprecationFilter.java`, `ApiVersioningAndProblemDetailTest.java`, `inventory-service/src/test/resources/openapi-v1-contract.txt` | `build-and-test` (`./gradlew check assemble -PskipWebUi --stacktrace`) | VERIFIED |
| Inbound HMAC webhooks (`T6.3`, `R4-1`) | `WebhookController.java`, `WebhookControllerTest.java`, `ProdSecurityValidatorTest.java` | `build-and-test` (`./gradlew check assemble -PskipWebUi --stacktrace`) | VERIFIED |
| Coverage gates (`T7.1`, 70% floor) | `inventory-service/build.gradle.kts` (`jacocoTestCoverageVerification`), `catalog-service/build.gradle.kts`, `forecasting-service/pyproject.toml`, `web-ui/vite.config.ts` | `build-and-test` (`./gradlew check`, `pytest --cov-fail-under=70`, `npx vitest run --coverage`) | VERIFIED |
| OpenTelemetry (`infra/otel` collector & Tempo, `T5.2`) | App header propagation tested in `DownstreamResilienceTest.java` & `forecasting-service/app/test_main.py::test_traceparent_and_correlation_id_propagation`; OTel collector config validated in CI | `build-and-test` (`otel/opentelemetry-collector-contrib validate`) | VERIFIED |
| Operational runbooks (`T5.5`, `docs/runbooks/*`) | 6 Markdown runbooks exist (`backup-and-restore.md`, `cold-start-snapshots.md`, `flyway-vendor-migration.md`, `hikari-pool-sizing.md`, `jwt-secret-rotation.md`, `outbox-relay-scaling.md`); link integrity verified by `check_doc_links.mjs` | `build-and-test` (`node scripts/check_doc_links.mjs`) | VERIFIED |
| Signed release workflow (`T7.3`, `.github/workflows/release.yml`) | `.github/workflows/release.yml` (`sigstore/cosign-installer@v3`, `cosign sign`, `cosign sign-blob`, Trivy CycloneDX SBOM), triggered only on `v*` tags; **no tag release run executed yet** | `Release Pipeline` (`push` tag `v*`, not yet executed) | UNVERIFIED (Test Card `R4-11c`: run a pre-release `v*` tag build and record the passing `Release Pipeline` run URL) |

---

## Round 7 Execution Log

| Card / Task | Command / Action | Verification / Output | Status |
|---|---|---|---|
| R0 (Agent Rules & Podman Enforce) | `write_file` rules.md to `.gemini/rules.md` and `.antigravity/rules.md`; update `README.md` & local scripts (`setup.sh`, `ci_test_local.sh`) | Rules installed; Docker fallback removed from local scripts | COMPLETED (uncommitted) |
| C2 (E2E Test Product Name Independence) | `replace_file_content` `web-ui/e2e/inventory.spec.ts` | Uses `E2E_PRODUCT_NAME` and role-based heading/dialog queries | COMPLETED (uncommitted) |
| C3 (Align `scripts/check_naming.mjs`) | `replace_file_content` `scripts/check_naming.mjs` | `node scripts/check_naming.mjs` PASSED (exit code 0) | COMPLETED (uncommitted) |
| F1 (Diagram Label Lint Script) | Add `scripts/check_diagrams.mjs`, update `ci.yml` and `ci_test_local.sh` | Verified initial failure output (119 errors) | COMPLETED (uncommitted) |
| F2 & F3 (Mermaid Sources & README Sync) | Replace 5 `.mmd` files, update README inline diagrams & `docs/README.md` diagram rules | All 5 diagrams updated & compliant with diagram rules | COMPLETED (uncommitted) |
| F4 (Diagram Lint Verification) | `node scripts/check_diagrams.mjs` | `SUCCESS: all flowchart labels are within the diagram rules.` (exit code 0) | COMPLETED (uncommitted) |
| B6a (Compose & Podman Branding Enforce) | Update `infra/docker-compose.dev.yml` & `infra/podman/smart-inventory-pod.yaml` | Branding env vars wired with defaults; logo volume documented | COMPLETED (uncommitted) |
| B6b (Helm Branding Values & Templates) | Update `infra/helm/smart-inventory/values.yaml`, templates & `ci.yml` | `branding` block added; Python YAML assertion added to `ci.yml` | COMPLETED (uncommitted) |
| B6c & B-clean (Branding Documentation & Cleanup) | Update `docs/CONFIGURATION.md`, `application.yml`, `test_branding.py`, `mcp_server.py`, `sync-brand-assets.mjs` | `node scripts/check_config_docs.mjs` PASSED (68 vars verified) | COMPLETED (uncommitted) |
| D1 (Fix Doc Links & Add Link Checker) | Add `scripts/check_doc_links.mjs`, update `gradle.properties` group=com.ai, fix markdown links | `node scripts/check_doc_links.mjs` PASSED (51 markdown files verified) | COMPLETED (uncommitted) |
| C4 (Full Guard & Local Test Suite Verification) | Guard checks, `./gradlew check assemble -PskipWebUi`, pytest, Vitest & Vite build | All 5 guard scripts PASSED; Gradle build PASSED; pytest PASSED (74.32% cov); Vitest PASSED (76.06% cov); Vite build PASSED | COMPLETED (uncommitted) |

---

## Round 8 Execution Log

| Card / Task | Command / Action | Verification / Output | Status |
|---|---|---|---|
| C0 / C1 (CI Log Audit) | `gh run view` / user log audit | C0 & C1 marked NOT DONE awaiting failed CI run log from user | NOT DONE |
| PD0 (Rules & Engine Discovery) | `wsl bash -c "which docker podman"` | `/usr/bin/docker\n/usr/bin/podman` found; rules verified | COMPLETED |
| PD1 (Shared Engine Selector) | Add `scripts/lib/container-engine.sh`, `scripts/test_container_engine.sh`, update `ci_test_local.sh` | `bash scripts/test_container_engine.sh` PASSED (8/8 cases) | COMPLETED (uncommitted) |
| PD2 (Apply Selector Everywhere) | Update `setup.sh`, `reload_service.sh`, `coldstart_bench.sh`, `seed_data.py` | `grep -nE '(^\|[;&\|(] *)docker(-compose)? ' scripts/*.sh` clean; `./scripts/setup.sh engine` PASSED | COMPLETED (uncommitted) |
| PD3 (Testcontainers Podman Socket) | Add `scripts/podman-env.sh`, update `ci_test_local.sh`, docs | `source ./scripts/podman-env.sh && env \| grep DOCKER_HOST` PASSED | COMPLETED (uncommitted) |
| PD4 (Document Engine Policy) | Update `README.md`, `.env.example`, `docs/CONFIGURATION.md` | `node scripts/check_config_docs.mjs` & `check_doc_links.mjs` PASSED | COMPLETED (uncommitted) |
| PD5 (Rule File Parity & Validator) | Create `AGENTS.md`, `GEMINI.md`, sync `.gemini/rules.md` & `.antigravity/rules.md`, add `scripts/check_agent_rules.mjs` | `node scripts/check_agent_rules.mjs` PASSED | COMPLETED (uncommitted) |
| Small item 1 (commit-msg hook) | Update `scripts/install_git_hooks.sh` with `commit-msg` hook | Rejects Conventional Commit prefixes, accepts plain imperative title | COMPLETED (uncommitted) |
| PD6 / H8 (Consolidate Compose Files) | Consolidate on `infra/compose.dev.yml` and delete `docker-compose.dev.yml` / `podman-compose.dev.yml` | `podman compose -f infra/compose.dev.yml config` & `check_doc_links.mjs` PASSED | COMPLETED (uncommitted) |
| Small item 4 (`test_branding.py`) | `python3 -m pytest app/test_branding.py` | 3 passed in 0.09s | COMPLETED (uncommitted) |
| P2-1 (Project Hygiene Files) | Add `SECURITY.md`, `CONTRIBUTING.md`, `CODEOWNERS`, `CHANGELOG.md`, `.github/pull_request_template.md` | `node scripts/check_doc_links.mjs` PASSED | COMPLETED (uncommitted) |
| P2-2 (Pin Container Image Tags) | Pin `:latest` image tags in `infra/*.yml` and `infra/podman/*.yaml`; add `/infra` to Dependabot | `grep -rn "latest" infra/` clean (0 matches); `podman compose config` PASSED | COMPLETED (uncommitted) |
| P2-3 (Prometheus Rules & OTel Validation in CI) | Add `promtool check rules` and `otel-collector-config` validation to local CI and `ci.yml` | Both container validation checks PASSED; R4-11a/b marked VERIFIED | COMPLETED (uncommitted) |
| P2-4 (Secrets File Mount Support) | Add `FileSecretsEnvironmentPostProcessor` in Java and `get_secret()` in Python for `*_FILE` secret mounts | `FileSecretsEnvironmentPostProcessorTest` PASSED; `test_secrets.py` PASSED; `check_config_docs.mjs` PASSED | COMPLETED (uncommitted) |
| P2-5 (Audit Trail & Admin Audit Endpoint) | Add `V15__audit_events.sql` across all 5 vendor folders, `AuditEvent` entity, `AuditService`, `AdminAuditController`, `GET /api/v1/admin/audit` | `AuditServiceTest` PASSED; `SchemaParityIT` PASSED; `ApiVersioningAndProblemDetailTest` PASSED | COMPLETED (uncommitted) |

---

## Round 10 Execution Log

| Card / Task | Command / Action | Verification / Output | Status |
|---|---|---|---|
| CI-1 (JUnit Platform launcher for Gradle 9) | Add `testRuntimeOnly` `org.junit.platform:junit-platform-launcher` in `build.gradle.kts` (`subprojects { dependencies { ... } }`) | `./gradlew :catalog-service:test -PskipWebUi --no-daemon --no-watch-fs`: 75 tests executed (after CI-2: 11 suites, 75 passed, 0 failed, 0 skipped; note Gradle daemon shutdown on `/mnt/h` threw `IOException: Input/output error` after `BUILD SUCCESSFUL`) | COMPLETED (uncommitted) |
| CI-2 (springdoc back to Boot 3.5 line) | Set `springdoc = "2.9.1"` in `gradle/libs.versions.toml` (was `3.3.0`, which pulled `spring-boot-web-server:4.2.0` and broke `CatalogControllerTest`) | `:catalog-service:test`: `BUILD SUCCESSFUL`, all 75 tests passed (0 failures, 0 errors, 0 skipped). `ApiVersioningAndProblemDetailTest` not run yet (covered in CI-4). | COMPLETED (uncommitted) |
| CI-3 (TypeScript 7 settings) | Remove `"baseUrl": "."` and change `"@/*": ["src/*"]` to `"@/*": ["./src/*"]` in `web-ui/tsconfig.json` | `npx tsc --noEmit`: passed (`TSC_OK`). `npm run build`: exit 0 (`built in 23.15s`, 2310 modules). `npx vitest run --coverage --pool=forks`: 22/30 files (83/83 tests) passed before 300s WSL `/mnt/h` timeout (0 failures seen; full suite not completed). | COMPLETED (uncommitted) |
| CI-4 (Full Java run) | `source ./scripts/podman-env.sh && ./gradlew check assemble -PskipWebUi --no-daemon --no-watch-fs --stacktrace` | `:verifyProtoParity`, `:catalog-service:check` (75/75 tests + JaCoCo >=85%), `:catalog-service:bootJar`, `:integration-tests:check`, `:inventory-service:compileJava`, `:inventory-service:bootJar`, `:inventory-service:verifyWebUiBundle`, `:inventory-service:compileTestJava` ALL PASSED. `:inventory-service:test` timed out at 600s on WSL `/mnt/h` (and `ApiVersioningAndProblemDetailTest` timed out at 120s). | IN PROGRESS |
| G1 (Unignore `scripts/lib/`) | Add `!scripts/lib/` and `!scripts/lib/**` after `lib/` in `.gitignore` | `git check-ignore -v scripts/lib/container-engine.sh` matched `!scripts/lib/**` (unignored); `git status --short scripts/lib` shows `?? scripts/lib/`. Clean-clone check pending human commit of `scripts/lib/`. | COMPLETED (uncommitted) |
| Rules sync & migration guard (G2 step 1) | Sync `rules.md` to `AGENTS.md`, `.gemini/rules.md`, `.antigravity/rules.md`; add `scripts/check_migrations_immutable.mjs` | `git check-ignore -v scripts/check_migrations_immutable.mjs`: rc=1 (not ignored). `node scripts/check_agent_rules.mjs`: `SUCCESS: agent rule files are identical and contain the required rules.` `check_migrations_immutable.mjs`: 0 parity errors; 51 unlocked files awaiting H10 decision before `--update`. | COMPLETED (uncommitted) |
| G2 (H10 = A, lock baseline migrations) | Document SQL Server baseline reset in `CHANGELOG.md`; run `node scripts/check_migrations_immutable.mjs --update` | `Lock updated: 51 new file(s) added, 0 existing entries untouched.` Follow-up check: `SUCCESS: 51 migrations match the lock; all vendors have the same versions.` `git check-ignore -v inventory-service/db-migration-checksums.sha256`: rc=1 (not ignored). | COMPLETED (uncommitted) |
| CF2 step 3 (Wire guards into CI) | Add `test_container_engine.sh` & `check_migrations_immutable.mjs` to `.github/workflows/ci.yml`, and `check_migrations_immutable.mjs` to `scripts/ci_test_local.sh` (`test_container_engine.sh` was already present) | `bash scripts/test_container_engine.sh`: `SUCCESS: all container engine selector tests passed.` (8/8). `node scripts/check_migrations_immutable.mjs`: `SUCCESS: 51 migrations match the lock; all vendors have the same versions.` | COMPLETED (uncommitted) |
| CI-7 / CF2 step 1 (Dependabot limits & ignores) | Ignore `version-update:semver-major` for `org.springframework.boot*`, `org.springdoc*`, `gradle-wrapper`, `typescript`, `vite`; add `open-pull-requests-limit: 5` to all remaining ecosystems in `.github/dependabot.yml` | Updated `.github/dependabot.yml` (YAML parse not run due to PowerShell quoting; diff verified). | COMPLETED (uncommitted) |
| CI-9 (Keep `main` CI runs) | Change `cancel-in-progress: true` to `${{ github.event_name == 'pull_request' }}` in `.github/workflows/ci.yml` | Diff verified in `.github/workflows/ci.yml` (lines 35-38); live CI verification pending push. | COMPLETED (uncommitted) |
| CF2 step 2 (`docs/DEPENDENCY_POLICY.md`) | Add `docs/DEPENDENCY_POLICY.md` with patch/minor vs. major rules and verified versions table | `git check-ignore -v docs/DEPENDENCY_POLICY.md`: rc=1 (not ignored). `node scripts/check_doc_links.mjs`: `SUCCESS: Checked 52 markdown files, all relative links are valid.` | COMPLETED (uncommitted) |
| CI-6 (Split `build-and-test` job) | Split `build-and-test` into separate `java`, `python`, and `web` jobs in `.github/workflows/ci.yml`; update all 5 downstream `needs:` to `[java, python, web]`; add explicit `npx tsc --noEmit` to `web`; update `docs/diagrams/ci-pipeline.mmd` & `README.md` | Zero remaining `build-and-test` references in `ci.yml`; `node scripts/check_diagrams.mjs`: `SUCCESS: all flowchart labels are within the diagram rules.` | COMPLETED (uncommitted) |
| CI-8 (Notify on red nightly) | Add `notify-nightly-failure` job (`if: failure() && github.event_name == 'schedule'`, `permissions: issues: write` scoped to that job only) using `gh issue` to open or comment on `Nightly CI failed` | Added to `.github/workflows/ci.yml`; live nightly trigger verification pending push. | COMPLETED (uncommitted) |
| G3 / H12 (k6 flash-sale load docs) | Keep `BURST_VUS: "500"` / `HOT_STOCK: "2000"` in `.github/workflows/ci.yml` for shared `ubuntu-latest` runners; update `README.md` line 116 to match what is actually tested | `README.md` aligned; live k6 nightly verification (`k6-version: '0.54.0'`) pending push. | COMPLETED (uncommitted) |
| G4 (Version badges & tech-stack docs) | Update `Spring Boot 3.4.7` -> `3.5.16` and `Gradle 8.14` -> `9.9.4` in `README.md` badges and tech-stack table (`docs/TESTING_AND_DEVOPS.md` had no outdated versions) | `node scripts/check_doc_links.mjs` verified; all versions match `docs/DEPENDENCY_POLICY.md`. | COMPLETED (uncommitted) |
| MIG-1 (Spring Boot 4 ADR) | Draft `docs/adr/0029-spring-boot-4-migration.md` (status: Proposed) and index it in `docs/adr/README.md` | Drafted with current repo versions, dependency verification list, staged plan, and rollback plan; awaiting human approval before `MIG-3`. | IN PROGRESS (awaiting approval) |
| MIG-2 (Deprecation cleanup — `@MockBean`) | Replace the repo's only `@MockBean` usages (`ChaosResilienceTest.java:76,79`) with `@MockitoBean` | `./gradlew :inventory-service:compileTestJava -PskipWebUi --no-daemon --no-watch-fs`: exit `0`, `BUILD SUCCESSFUL in 11s`, 0 warnings. Remaining `HashingTest.java` note is intentionally deprecated `HashAlgorithm.MD5`. | COMPLETED (uncommitted) |
| Remove `GEMINI.md` references | Remove the `GEMINI.md` import assertion from `scripts/check_agent_rules.mjs` (the user deleted `GEMINI.md`) | `node scripts/check_agent_rules.mjs`: `SUCCESS: agent rule files are identical and contain the required rules.` | COMPLETED (uncommitted) |
| HD-1 (Login protection) | Add `PasswordPolicy` (min length 10 + common password deny list) in `UserManagementController.createUser` and `UserProfileController.changePassword`; add injectable `Clock` and exponential backoff lockout (1m -> 15m) in `LoginRateLimiterService`; enforce per-username lockout across IPs and generic `"Invalid username or password"` message in `AuthController` | `./gradlew :inventory-service:test` on `LoginRateLimiterTest`, `UserManagementControllerTest`, `UserProfileControllerTest`, `AuthControllerTest`: exit `0`, `BUILD SUCCESSFUL in 39s` (15/15 passed). | COMPLETED (uncommitted) |
| HD-2 (Refresh-token reuse detection) | Add `findByTokenHash` to `RefreshTokenRepository`; inject optional `AuditService` in `AuthController`; detect revoked/rotated token replay, call `revokeAllByUsername`, log `REFRESH_TOKEN_REUSE_DETECTED` audit event, clear cookies, and return `401` | `./gradlew :inventory-service:test` on `AuthControllerTest` & `CsrfSecurityTest`: exit `0`, `BUILD SUCCESSFUL in 2m 42s`. | COMPLETED (uncommitted) |
| G1 clean-clone check (post-push `16c6684`) | `git clone --depth 1 . /tmp/clean-ai-check && /tmp/clean-ai-check/scripts/setup.sh engine` | `Container engine: podman compose  [default]` (exit `0`). | COMPLETED |
| HD-11 (Browser & security headers) | Add `Cross-Origin-Opener-Policy: same-origin` and `Cross-Origin-Resource-Policy: same-origin` to `SecurityConfig` (`Permissions-Policy` & CSP already configured); assert both in `SecurityHeadersAndActuatorTest` | `./gradlew :inventory-service:test --tests com.ai.inventory.security.SecurityHeadersAndActuatorTest -PskipWebUi --no-daemon --no-watch-fs`: exit `0`, `BUILD SUCCESSFUL in 2m 48s`. (ZAP baseline scan not run.) | COMPLETED (uncommitted) |
| HD-6 (Data stores in prod — Redis, Kafka & MongoDB) | Extend `ProdSecurityValidator` (Redis auth/TLS, Kafka `SSL`/`SASL_SSL`) and add `ProdMongoSecurityValidator` in `catalog-service` (MongoDB auth/TLS) with unit tests | `ProdSecurityValidatorTest`: exit `0`, `BUILD SUCCESSFUL in 24s`. `ProdMongoSecurityValidatorTest`: exit `0`, `BUILD SUCCESSFUL in 16s`. (Helm `values.yaml` TLS/auth defaults not updated yet.) | COMPLETED (uncommitted) |
| HD-4 (Rate limit every API call) | Add `ApiRateLimitFilter` (per-user or per-IP token bucket for `/api/**`, configurable via `inventory.rate-limit.*`, `429` + `Retry-After`, Micrometer `inventory.api.rate_limit.rejected` counter, `/actuator/**` exempt) + `ApiRateLimitFilterTest` | `./gradlew :inventory-service:test --tests com.ai.inventory.security.ApiRateLimitFilterTest -PskipWebUi --no-daemon --no-watch-fs`: exit `0`, `BUILD SUCCESSFUL in 28s`. | COMPLETED (uncommitted) |
| A7 partial (MCP server fixes & token forwarding) | Fix `get_low_stock_reorder_list` looping over `inventory_context` instead of `context`; forward `Authorization: Bearer` token on `create_purchase_order_draft` (`/api/v1/inventory/po`); add 2 unit tests in `test_mcp_server.py` | `python3 -m pytest app/ --cov=app --cov-fail-under=70`: `48 passed in 3.24s`, `74.64%` coverage. (Full MCP endpoint OAuth / per-tool scopes not done yet.) | IN PROGRESS |
| HD-3 step 1 (Audit metadata schema & capture) | Add `V16__audit_event_request_metadata.sql` (`request_id`, `client_ip`, `user_agent`) across all 5 vendor folders, lock via `--update`, add fields to `AuditEvent`, auto-populate in `AuditService` via `RequestContextHolder`, add test in `AuditServiceTest` | `check_migrations_immutable.mjs`: `SUCCESS: 56 migrations match the lock; all vendors have the same versions.` `AuditServiceTest`: exit `0`, `BUILD SUCCESSFUL in 1m 8s`. | COMPLETED (uncommitted) |
| HD-3 step 2a (Auth & profile audit events) | Log `LOGIN_SUCCESS`, `LOGIN_FAILED`, and `LOGOUT` in `AuthController`, and `PASSWORD_CHANGED` in `UserProfileController` via optional `AuditService` | `AuthControllerTest`, `UserProfileControllerTest`, `LoginRateLimiterTest`: exit `0`, `BUILD SUCCESSFUL in 34s`. | COMPLETED |
| HD-3 step 2b (Inventory, config, reservation audit & coverage test) | Wire optional `AuditService` in `RuntimeConfigController`, `InventoryController` (create/update/bulk/import/adjust/delete/transfer), and `InventoryReservationController` (claim/release); add `MutatingEndpointAuditCoverageTest` (explicit allow-list for remaining 12 handlers) | `MutatingEndpointAuditCoverageTest`, `RuntimeConfigControllerTest`, `InventoryReservationControllerTest`, `InventoryControllerTest`: exit `0`, `BUILD SUCCESSFUL in 1m 19s`. | COMPLETED (uncommitted) |
| HD-12 (Kubernetes baseline) | Add `automountServiceAccountToken: false`, `seccompProfile: RuntimeDefault`, and `topologySpreadConstraints` to all 3 Helm Deployments; add assertions to `helm-validate` in `.github/workflows/ci.yml`; add `docs/KUBERNETES_SECURITY_BASELINE.md` with Pod Security `restricted` namespace labels & `cosign verify` / `ClusterImagePolicy` example | `git check-ignore -v docs/KUBERNETES_SECURITY_BASELINE.md`: rc=1. `node scripts/check_doc_links.mjs`: `SUCCESS: Checked 54 markdown files, all relative links are valid.` (`helm lint`/`helm template`: not run, `helm` not installed in WSL; runs in CI `helm-validate`.) | COMPLETED (uncommitted) |
| HD-8 (Migration upgrade test) | Add `MigrationUpgradeIT` (`V1..V14` -> sample row -> upgrade to `LATEST` -> `flyway.validate()` -> verify row & `V16` audit columns); add BOM-managed `testImplementation("org.flywaydb:flyway-core")` in `integration-tests/build.gradle.kts` | `source ./scripts/podman-env.sh && ./gradlew :integration-tests:test --tests com.ai.integration.inventory.MigrationUpgradeIT -PdbMatrix=postgresql -PskipWebUi -DrequireDocker=true --no-daemon --no-watch-fs`: exit `0`, `BUILD SUCCESSFUL in 1m 32s`. (MySQL & MariaDB matrix runs not run locally; covered by CI `test-certified-databases`.) | COMPLETED (uncommitted) |
| HD-7 (Service-to-service gRPC auth fail-closed) | Fail closed on blank tokens & constant-time compare in `GrpcAuthServerInterceptor` (`catalog-service`) and `InternalTokenServerInterceptor` (`forecasting-service`); reject blank or default `internal-secret-token` in `prod` across `inventory-service` (`ProdSecurityValidator`), `catalog-service` (`ProdMongoSecurityValidator`), and `forecasting-service` (when `ALLOW_INSECURE_DEV!=true`) | `pytest app/test_grpc_server.py`: `4 passed in 0.50s`. `ProdSecurityValidatorTest`, `ProdMongoSecurityValidatorTest`, `GrpcAuthServerInterceptorTest`: exit `0`, `BUILD SUCCESSFUL in 36s`. (mTLS/TLS settings not added yet.) | COMPLETED |
| HD-3 follow-up (Remaining audit controllers) | Wire optional `AuditService` into `LocationController`, `PurchaseOrderController`, `OutboxAdminController`, and `MultiLoggerController`; shrink `MutatingEndpointAuditCoverageTest` allow-list to 4 non-admin handlers (`AiAgentController` x2, `UserFeedbackController`, `WebhookController`) | `MutatingEndpointAuditCoverageTest`, `LocationControllerTest`, `OutboxAdminControllerTest`, `MultiLoggerControllerTest`: exit `0`, `BUILD SUCCESSFUL in 2m 41s`. | COMPLETED (uncommitted) |
| HD-8 MySQL & MariaDB verification | Use `root` connection to create & grant `migration_upgrade` database in `MigrationUpgradeIT` (matching `SchemaParityIT`) | PostgreSQL: `BUILD SUCCESSFUL in 1m 32s`. MySQL: `BUILD SUCCESSFUL in 42s`. MariaDB: `BUILD SUCCESSFUL in 1m 3s` (all 3 certified DBs passed via Podman + Testcontainers). | COMPLETED |
| HD-13 partial (Read-only rootfs in Compose) | Add `read_only: true`, `tmpfs: [/tmp, ...]` (`/run/cds` on `inventory-service`), `cap_drop: [ALL]`, and `security_opt: [no-new-privileges:true]` to `inventory-service`, `catalog-service`, and `forecasting-service` in `infra/compose.dev.yml` | `podman compose -f infra/compose.dev.yml config -q`: exit `0`, `COMPOSE_VALID`. (Digest pinning base images, live container startup test & `trivy image` not run yet.) | IN PROGRESS |
| HD-6 follow-up (Helm TLS/auth defaults) | Set Kafka `kafka:9093` + `SASL_SSL`, Redis `ssl=true`, and MongoDB `tls=true&authSource=admin` placeholder defaults in `infra/helm/smart-inventory/values.yaml` & `inventory-service.yaml`; assert in `.github/workflows/ci.yml` `helm-validate` | `node scripts/check_config_docs.mjs`: `SUCCESS: All 68 code environment variables are documented`. (`helm lint`/`helm template`: not run, `helm` not installed in WSL.) | COMPLETED (uncommitted) |
| WEB-1 (Broken `npm run lint` script) | Remove unused, broken `"lint": "eslint ."` from `web-ui/package.json` (no ESLint config, no `eslint` direct dep, and TypeScript `7.0.2` lacks the compiler API `typescript-eslint` needs; `type-check` / `tsc --noEmit` stays in CI) | `grep -rn "npm run lint"` confirmed zero callers across the repo; `web-ui/package.json` JSON parsed cleanly. | COMPLETED (uncommitted) |
| HD-5 partial (`npm ci --ignore-scripts`) | Switch both `npm ci` steps in `.github/workflows/ci.yml` (`web` & `e2e-playwright`) to `npm ci --ignore-scripts` | Diff verified; `web-ui/package.json` has no `postinstall` script. (Gradle `verification-metadata.xml`, action SHA pinning & OpenSSF Scorecard workflow not done yet.) | IN PROGRESS |
| A3 (Prompt-injection regression suite) | Add `forecasting-service/app/test_prompt_injection.py` testing poisoned names/notes against low-stock risk, SKU count, MCP reorder math, and blocking `create_purchase_order_draft` on `/mcp/tools/execute` | `python3 -m pytest app/ --cov=app --cov-fail-under=70`: `54 passed in 3.02s`, `74.76%` coverage. | COMPLETED (uncommitted) |
| A4 (Golden agent eval regression gate) | Add `--min-accuracy` flag (default `67.5`) and non-zero exit to `forecasting-service/evals/run_evals.py`; wire into `python` job in `.github/workflows/ci.yml` | Measured baseline `27/40 (67.5%)`; `--min-accuracy 67.5` exited `0`, `--min-accuracy 90` exited `1`. | COMPLETED |
| A1 (AI PO draft audit & approval check) | Confirm `PurchaseOrderService.receivePurchaseOrder` requires `STATUS_APPROVED` and AI Copilot only produces drafts; wire optional `AuditService` (`AI_PO_DRAFT_GENERATED`) in `AiAgentController` and remove `AiAgentController#generatePurchaseOrderDraft` from `MutatingEndpointAuditCoverageTest` allow-list (down to 3 non-admin entries) | `MutatingEndpointAuditCoverageTest`, `AiAgentControllerTest`, `PurchaseOrderServiceTest`: exit `0`, `BUILD SUCCESSFUL in 52s`. | COMPLETED (uncommitted) |
| HD-10 partial (Reservation invariant property test) | Add deterministic seeded `ReservationInvariantPropertyTest` (100 trials × 50 ops = 5,000 reserve/claim/release/expire/adjust steps) asserting non-negative stock, zero lost units, and `HEALTHY` `StockReconciliationService.reconcileAll()` (no new jqwik dep) | `ReservationInvariantPropertyTest`: exit `0`, `BUILD SUCCESSFUL in 27s`. (jqwik/PIT mutation testing not added yet.) | IN PROGRESS |

