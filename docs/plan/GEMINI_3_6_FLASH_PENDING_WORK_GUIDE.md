# Gemini 3.6 Flash Execution Guide: Pending Verification, Cleanup, and Git Commits

This guide covers all remaining pending work in `AgenticInventory` after the Round 3 implementation and documentation updates. Everything in the working tree is implemented; what remains requires a **WSL terminal with Git, Gradle, Node.js, Python, and Docker**.

---

## 0. Non-Negotiable Rules

1. **WSL Only:** Run every command (`git`, `./gradlew`, `npm`, `npx`, `python3`, `pytest`, `helm`, `docker`/`podman`) inside **WSL** at the repository root (e.g., `/mnt/h/GitHubProjects/AgenticInventory`), never in Windows CMD or PowerShell.
2. **NO Commit Message Prefixes:** Per `.gemini/rules.md`, **NEVER** use Conventional Commit prefixes (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `style:`, `test:`). Every commit title must be a plain, direct, imperative sentence starting with a capital letter.
3. **Evidence Rule for `PROGRESS.md`:** Never mark any task `COMPLETED` in `docs/plan/PROGRESS.md` unless **both** its real commit hash and pasted verification output are recorded in `PROGRESS.md`.
4. **Never Stage Ignored/Generated Artifacts:** Never commit `.env`, `inventory-service/src/main/resources/static/` (generated UI bundle), `**/build/`, `node_modules/`, or `__pycache__/`.
5. **Preserve Maintainer Decisions:**
   - **Strict `SKIP LOCKED` only (ADR 0027):** Do not reintroduce `COUNTER`, `SHARDED_COUNTER`, `UNIT_POOL_OPTIMISTIC`, or `kill-switch`.
   - **No version/Enterprise badges in UI:** Keep version/build/JVM/DB info inside the closable `ProjectInfoModal` triggered by clicking the **`SI`** icon in `Navbar.tsx` (`GET /api/v1/system/about`).

---

## 1. Inspect Working Tree & Clean Up Retired Files

Start in WSL and inspect current status:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory
git status --short
```

Remove the two retired `CounterReservationAllocator` tombstone files (converted to comment-only stubs when no `delete_file` tool was available) and untrack any cached `__pycache__`:

```bash
git rm inventory-service/src/main/java/com/smartinventory/inventory/service/reservation/CounterReservationAllocator.java \
       inventory-service/src/test/java/com/smartinventory/inventory/service/reservation/CounterReservationAllocatorTest.java
git rm -r --cached forecasting-service/app/__pycache__ 2>/dev/null || true
```

---

## 2. Run Remaining Verification Commands

Run these checks in WSL and save the last ~15 lines of output for pasting into `docs/plan/PROGRESS.md`:

### A. Java & Gradle Full Verification + 70% JaCoCo Coverage Gates
*(Note: `:inventory-service:jacocoTestCoverageVerification` previously exceeded the IDE MCP 180s timeout when run monolithically; run it cleanly in WSL.)*

```bash
./gradlew :inventory-service:buildWebUi
./gradlew :inventory-service:jacocoTestCoverageVerification -PskipWebUi
./gradlew :catalog-service:check
./gradlew :integration-tests:test -PskipWebUi
```

### B. Real Database Testcontainers Matrix (Docker required in WSL)

```bash
./gradlew :integration-tests:test -PdbMatrix=postgresql,mysql,mariadb -DrequireDocker=true
```

### C. Web UI Unit Tests (Vitest 70% Gate), Build & Playwright E2E
*(Already verified locally via `./gradlew :inventory-service:testWebUi`: `tsc --noEmit` and all 20 Vitest test files passed with **72.3% statements / 74.29% lines** >= 70% threshold. `web-ui/src/test/setup.ts` defines `ResizeObserver`, `scrollIntoView`, and `URL.createObjectURL` polyfills, and `web-ui/vite.config.ts` sets `pool: 'threads'` with `maxWorkers: 2` to prevent WSL worker spawn timeouts.)*

```bash
./gradlew :inventory-service:testWebUi
# Or directly in WSL:
(cd web-ui && npm ci && npx tsc --noEmit && npx vitest run --coverage && npm run build)
```

For Playwright E2E (either run locally against a booted stack or verify in CI):

```bash
(cd web-ui && npx playwright test)
```

### D. Forecasting Service (Pytest 70% Gate) & Proto Parity
Create/activate an isolated Python virtual environment in WSL first so `grpcio` and `pytest-cov` are available (do not install globally or commit `.venv/`):

```bash
python3 -m venv forecasting-service/.venv
(cd forecasting-service && .venv/bin/pip install -q -r requirements.txt && .venv/bin/python -m pytest app/ --cov=app --cov-fail-under=70)
python3 scripts/check_proto_parity.py
```

### E. Infrastructure, Helm, Prometheus Rules & Mermaid Diagrams

```bash
docker compose -f infra/docker-compose.dev.yml config -q
```

If `helm` is not yet installed in WSL, install it or let the `helm-validate` GitHub Actions job verify it:

```bash
# Optional WSL install: curl -fsSL https://raw.githubusercontent.com/helm/helm/main/scripts/get-helm-3 | bash
helm lint infra/helm/smart-inventory
helm template smart-inventory infra/helm/smart-inventory \
  --set security.jwtSecret=test-secret-at-least-32-bytes-long-value \
  --set security.forecastingApiKey=test-forecasting-key > /tmp/rendered.yaml
```

If `promtool` and `mmdc` (`@mermaid-js/mermaid-cli`) are installed in WSL:

```bash
promtool check rules infra/prometheus/alerts.yml
./scripts/render_diagrams.sh
```

Quick sanity check confirming zero `%%{init` directives in Mermaid sources and zero navbar version badges:

```bash
grep -rn "%%{init" README.md docs/diagrams
grep -rnE "v1\.0|Enterprise" web-ui/src/components/Navbar.tsx || echo "Clean: no badges"
```

---

## 3. Stage & Commit in Logical Batches (Plain Imperative Titles, No Prefixes)

Verify `git status --short` so you stage **only** intended files for each batch. Do **not** use `git add -A` blindly until verified clean.

### Commit 1: Strict `SKIP LOCKED`, Auto-Dialect & Database Matrix (`R3-C1`–`R3-C7`, ADR 0021/0025/0027)
Stage the database capability/dialect classes, `CounterReservationAllocator*` deletions, `application.yml`, capability/DB tests, `docs/ADDING_JDBC_DRIVER.md`, `Dockerfile`/`entrypoint.sh`, and ADRs `0021`, `0025`, `0027`, `docs/adr/README.md`:

```bash
git commit -m "Enforce strict SKIP LOCKED reservations, auto-dialect resolution, and supported DB version checks"
```

### Commit 2: Security Hardening, Cookie/CSRF Auth & `prod` Fail-Fast (`T4.1`, `R3-F`/`T4.2`, `T4.3`, `T4.4`)
Stage `ProdSecurityValidator*`, `SecurityConfig`, `AuthController`, `JwtAuthenticationFilter`, `SqlInjectionDetector`, parameterised `db/dialect/*QueryDialect.java`, DTO validation updates, `web-ui` cookie/CSRF updates (`client.ts`, `AuthContext.tsx`, login views, tests), `CsrfSecurityTest`, `SecurityHeadersAndActuatorTest`, `InputValidationAndParameterizedSqlTest`, and `catalog-service` CORS/actuator config:

```bash
git commit -m "Add HttpOnly cookie CSRF authentication, prod fail-fast validator, and security headers"
```

### Commit 3: Inventory Reconciliation, Delta CSV Import, Actor/Idempotency, Soft Delete & Transfers (`T3.1`–`T3.5`)
Stage Flyway migrations `V10` and `V11` across **all 5 vendor folders** (`postgresql`, `mysql`, `sqlserver`, `oracle`, `db2`), `StockTransactionType`, `ActorContext`, `Idempotency*`, `StockReconciliationService*`, `ReconciliationController*`, `InventoryItem`/`InventoryService`/`InventoryController`/`StockPositionRepository`/`PurchaseOrderRepository`/`BulkDataImporter`/`AiAgentService` changes, `CsvImportWizard*`, and related unit + `ReconciliationIT` / `SchemaParityIT` tests:

```bash
git commit -m "Implement pool reconciliation, delta CSV imports, actor idempotency, soft delete, and transfers"
```

### Commit 4: API v1 Versioning, RFC 7807 Errors, Webhooks, Catalog Valuation & About Modal (`T6.x`, `R3-A3`, `R3-B1`, `R3-B3`)
Stage `ApiDeprecationFilter`, `GlobalExceptionHandler`, `/api/v1` controller mappings, `WebhookController*`, `SystemAboutController*`, `inventory-service/build.gradle.kts` (`bootBuildInfo`), `openapi-v1-contract.txt`, `0028-multi-tenancy-architecture-decision.md`, `web-ui` API v1 + `InventoryDashboard*` + `ItemDrawer*` + `Navbar*` + `ProjectInfoModal.tsx` + `api/system.ts` + `App.tsx`, and `ApiVersioningAndProblemDetailTest` / `WebhookControllerTest` / `PaginationAndSummaryTest`:

```bash
git commit -m "Add API v1 versioning, RFC 7807 errors, signed webhooks, catalog valuation, and About modal"
```

### Commit 5: Resilience4j, OpenTelemetry, Kafka DLQ Replay, Runbooks & Forecasting gRPC (`T5.1`–`T5.6`, `R3-D1a`–`R3-D1c`)
Stage `DownstreamResilienceConfig`, `CatalogCacheService`, `logback-spring.xml`, `CorrelationIdFilter`, `V12__kafka_consumed_events.sql` (all 5 vendor folders), `ConsumedEvent*`, `InventoryEventConsumer`, `OutboxEventRepository`, `OutboxAdminController*`, `LoggingAdmin*`, `InventoryReservationController*`, `CapabilityReadinessHealthIndicator`, `docs/runbooks/*`, `forecasting-service/` (`forecaster.py`, `grpc_server.py`, `main.py`, `test_grpc_server.py`, `test_main.py`, `requirements.txt`), `catalog-service` gRPC health/auth updates, and `scripts/check_proto_parity.py` + root `build.gradle.kts`:

```bash
git commit -m "Add Resilience4j, OpenTelemetry tracing, Kafka DLQ replay, runbooks, and gRPC health parity"
```

### Commit 6: Coverage Gates, Helm/Supply-Chain CI, k6 Flash-Sale Tests & Signed Releases (`T7.1`–`T7.3`, `T4.6`, `R3-B2`, `R3-D1d`, `R3-D1e`, `R3-D2`)
Stage `gradle/libs.versions.toml`, coverage configs (`inventory-service/build.gradle.kts` including `testWebUi`, `catalog-service/build.gradle.kts`, `forecasting-service/pyproject.toml`, `web-ui/vite.config.ts`, `web-ui/src/test/setup.ts`, and the `web-ui/src/**/*.test.*` suites), `infra/load-tests/*`, `infra/prometheus/alerts.yml`, `infra/docker-compose.dev.yml`, `infra/otel-collector-config.yaml`, `infra/tempo.yaml`, `infra/helm/smart-inventory/templates/*`, `.github/workflows/ci.yml`, `.github/workflows/release.yml`, `.github/dependabot.yml`, `.trivyignore`, and `web-ui/e2e/inventory.spec.ts`:

```bash
git commit -m "Enforce 70 percent coverage gates, Helm and supply-chain CI checks, k6 flash-sale tests, and Cosign releases"
```

### Commit 7: Documentation, Clean Diagrams & Final `PROGRESS.md` Update (`R3-A1`, `R3-A2`, `R3-A4`)
1. Inspect the 6 created commit hashes:
   ```bash
   git log -n 6 --oneline
   ```
2. Update `docs/plan/PROGRESS.md`:
   - Paste the actual verification command outputs captured in Section 2.
   - Replace `-` in the Round 3 table `Commits` column with the real 7-character SHAs from `git log -n 6 --oneline`.
   - Flip every locally verified & committed row (e.g. `R3-A1`–`R3-A4`, `R3-B1`, `R3-B3`, `R3-C1`, `R3-C2`, `R3-C4`–`R3-C7`, `R3-F`, `T3.1`–`T3.5`, `T4.1`, `T4.3`, `T4.4`, `T5.1`–`T5.6`, `T6.x`, `T7.1`, `R3-D1a`–`R3-D1c`, `R3-D2`) from `IN PROGRESS` to `COMPLETED` (keeping CI-only items like `R3-B2`, `R3-C3`, `T7.2`, `T7.3`, `R3-D1d`, `R3-D1e`, `RM-3`, `A5` as `IN PROGRESS` until GitHub Actions passes).
   - Remove the temporary `Pending Git Commits` block at the bottom of `PROGRESS.md`.
3. Verify no unintended files remain (`git status --short`), stage `README.md`, `docs/diagrams/*`, `docs/README.md`, `docs/plan/PROGRESS.md` (and `docs/plan/GEMINI_3_6_FLASH_PENDING_WORK_GUIDE.md` if keeping, or `rm` it if meant as temporary):

```bash
git commit -m "Update README, Mermaid diagrams, and verified Round 3 progress log"
```

---

## 4. Push & Verify GitHub Actions / Nightly Matrix

After pushing to GitHub:

1. Confirm all PR workflows pass end-to-end:
   - `build-and-test` (Gradle, JaCoCo 70%, pytest 70%, Vitest 70%, proto parity)
   - `test-certified-databases` (PostgreSQL, MySQL, MariaDB Testcontainers)
   - `e2e-playwright` (cookie/CSRF & UI E2E)
   - `helm-validate` (`helm lint`, `helm template`, `NetworkPolicy` & gRPC assertions)
   - `supply-chain-security` & `codeql-analysis` (Trivy, CycloneDX SBOM, CodeQL)
2. Trigger or inspect nightly workflows:
   - `test-supported-databases` (SQL Server, Oracle 23 Free, IBM Db2 LUW — collect `db-support-<engine>.json` artifacts)
   - `flash-sale-load-test` (`infra/load-tests/k6-flash-sale.js` 2,000-VU burst)
3. Once all GitHub workflows pass cleanly, update the remaining CI-gated rows in `docs/plan/PROGRESS.md` to `COMPLETED` with workflow run references and commit:
   ```bash
   git commit -m "Record passing GitHub Actions CI and nightly matrix verification in progress log"
   ```
