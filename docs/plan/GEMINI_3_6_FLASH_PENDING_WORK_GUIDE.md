# Next Actions Guide: Verify Docker/CI Fixes, Push `main`, Trigger Full `workflow_dispatch` Run, and Record Passing CI

All 4 failing jobs from GitHub Actions run [`47510738480`](https://github.com/ervivekumrao/Agentic-inventory/actions/runs/47510738480) (`Supply Chain Scan & CycloneDX SBOM (T4.6)`, `Nightly Flash-Sale Load Test (k6)`, `Supported/Experimental Database (sqlserver)`, and `Web UI Playwright E2E`) have been diagnosed and patched in the working tree, with local unit, H2 integration, Web UI, proto parity, and `bootJar` checks passing.

Because `Nightly Flash-Sale Load Test (k6)` and `Supported/Experimental Database (sqlserver)` only run on `schedule` or `workflow_dispatch` (not on `push`), next actions require verifying the working tree, optionally running Docker-backed checks in **WSL**, pushing to `main` (without committing `logs.log`), manually triggering `workflow_dispatch`, and watching all jobs pass.

---

## 0. Non-Negotiable Rules

1. **WSL Only for CLI Commands:** Run `./gradlew`, `git`, `docker`, `trivy`, `npx`, and `gh` inside **WSL** at `/mnt/h/GitHubProjects/AgenticInventory`.
2. **NO Commit Message Prefixes:** Never use Conventional Commit prefixes (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `style:`, `test:`, `ci:`, `build:`). Use plain, direct, imperative titles starting with a capital letter.
3. **Never Stage Logs or Generated Artifacts:** Never stage `logs.log`, `.env`, `**/build/`, `node_modules/`, `sbom-*.cdx.json`, `web-ui/playwright-report/`, or `web-ui/test-results/`. Inspect `inventory-service/src/main/resources/static/templates/inventory_import_template.csv` before staging and only include it if intended.
4. **Evidence Rule for `docs/plan/PROGRESS.md`:** Never mark CI jobs verified in `docs/plan/PROGRESS.md` until you directly observe the passing GitHub Actions run URL/ID after pushing these fixes.

---

## 1. Summary of Fixes Applied & Local Checks Already Passed

### Applied Fixes in Working Tree
- **Supply Chain CVEs (12 HIGH findings in `inventory-service` image):**
  - `gradle/libs.versions.toml` & `build.gradle.kts`: Added `jackson-bom = "2.23.0"` (`extra["jackson-bom.version"]`, `jackson-core`, `jackson-databind`) and `lz4-java = "1.15.0"` constraints across `subprojects` to patch `CVE-2026-106451` (`lz4-java`), `CVE-2026-89407`, `CVE-2026-89425` (`jackson-core`), `CVE-2026-68497`, `CVE-2026-91776`, and `CVE-2026-91777` (`jackson-databind`).
- **k6 Flash-Sale Load Test (`connection refused` on `localhost:8081`):**
  - `.github/workflows/ci.yml` (`flash-sale-load-test`): Replaced `grafana/k6-action@v0.3.1` (Docker bridge container whose `localhost` isolated it from host `:8081`) with native `k6` `v2.4.0` binary download + SHA-256 checksum verification (`5a5ecf23529ccf93135bc7e5b0c1cd5126ecf5f2672e22eed1556a0ab74abb87`), `mkdir -p build`, `SPRING_KAFKA_LISTENER_AUTO_STARTUP: "false"`, and a failure-only tail of `/tmp/inventory-k6.log`.
- **SQL Server (`SchemaParityIT` / Hibernate `ddl-auto=validate`):**
  - `inventory-service/src/main/resources/db/migration/sqlserver/V9__create_user_refresh_tokens_table.sql`: Changed `expires_at` and `created_at` from `DATETIMEOFFSET` / `SYSDATETIMEOFFSET()` to `DATETIME2` / `CURRENT_TIMESTAMP` so they match `RefreshToken` (`java.time.Instant`).
- **Web UI Playwright E2E (`inventory.spec.ts`) & Gradle `-PskipWebUi`:**
  - `inventory-service/src/main/java/com/smartinventory/inventory/kafka/OutboxRelayService.java`: Gated bean with `@ConditionalOnProperty(name = "app.messaging.provider", havingValue = "kafka", matchIfMissing = true)` so `APP_MESSAGING_PROVIDER=in-memory` stops scheduled outbox polling against absent `localhost:9092` (also added `SPRING_KAFKA_LISTENER_AUTO_STARTUP: "false"` to `e2e-playwright` in `.github/workflows/ci.yml`).
  - `inventory-service/build.gradle.kts`: Guarded `processResources` -> `dependsOn("buildWebUi")` with `if (!project.hasProperty("skipWebUi"))`.
  - `inventory-service/src/test/java/com/smartinventory/inventory/security/CsrfSecurityTest.java`: Added `operatorCookieSessionCanCreateAndAdjustStockViaV1Api()`.
  - `web-ui/src/components/ItemDrawer.test.tsx`: Added explicit assertion for `'Stock adjusted successfully!'`.
  - `web-ui/e2e/inventory.spec.ts`: Added debounced search `GET /api/v1/inventory` response wait, explicit `POST /api/v1/inventory/{sku}/adjust` response assertion (`response.ok()` with status/body diagnostic), 10s timeout on `'Stock adjusted successfully!'`, and `console.error` / `pageerror` / `>= 400` API response assertions.

### Local Checks Already Verified
- `./gradlew :inventory-service:testWebUi`: passed (`tsc --noEmit` + Vitest coverage)
- `./gradlew :inventory-service:test -PskipWebUi` (executed across 4 sequential package batches): 334 passed, 0 failed
- `./gradlew :catalog-service:test`: 74 passed, 0 failed
- `./gradlew :integration-tests:test -PskipWebUi` (H2 mode): 17 passed, 0 failed
- `./gradlew :verifyProtoParity`: passed
- `./gradlew :inventory-service:bootJar :catalog-service:bootJar -PskipWebUi`: passed

---

## 2. Pre-Push Verification in WSL (Docker-Backed & Dependency Checks)

### Step 2.1: Inspect Working Tree & Verify Resolved Dependency Versions
```bash
cd /mnt/h/GitHubProjects/AgenticInventory
git status --short
git diff inventory-service/src/main/resources/static/templates/inventory_import_template.csv

./gradlew :inventory-service:dependencyInsight --configuration runtimeClasspath --dependency jackson-databind | grep -E "jackson-databind|2\.23\.0"
./gradlew :inventory-service:dependencyInsight --configuration runtimeClasspath --dependency jackson-core | grep -E "jackson-core|2\.23\.0"
./gradlew :inventory-service:dependencyInsight --configuration runtimeClasspath --dependency lz4-java | grep -E "lz4-java|1\.15\.0"
```

### Step 2.2: Run Docker-Backed Checks Locally (SQL Server & Trivy Image Scan)
If Docker Desktop WSL integration is running, verify the two Docker-dependent fixes locally before pushing:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory

# 1. SQL Server Testcontainers integration suite (verifies V9 DATETIME2 fix in SchemaParityIT)
./gradlew :integration-tests:test -PdbMatrix=sqlserver -DrequireDocker=true --stacktrace

# 2. Build inventory-service bootJar + image & scan with Trivy (verifies 0 HIGH/CRITICAL CVEs)
./gradlew :inventory-service:bootJar :catalog-service:bootJar -PskipWebUi
docker build -t smart-inventory/inventory-service:ci inventory-service/
docker run --rm -v /var/run/docker.sock:/var/run/docker.sock \
  -v "$(pwd)/.trivyignore":/.trivyignore \
  aquasec/trivy:0.70.0 image --severity CRITICAL,HIGH --ignore-unfixed \
  --ignorefile /.trivyignore --exit-code 1 smart-inventory/inventory-service:ci
```

*(If Trivy surfaces any remaining CVE in `inventory-service` or base OS layers, upgrade the affected package first; only add an expiring `.trivyignore` entry if no upstream fix exists.)*

---

## 3. Commit & Push to `main` (Zero Conventional Commit Prefixes)

Verify `logs.log` is NOT staged, and decide whether to include or restore `inventory_import_template.csv` before committing:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory

git add .github/workflows/ci.yml \
        gradle/libs.versions.toml \
        build.gradle.kts \
        inventory-service/build.gradle.kts
git commit -m "Upgrade Jackson and lz4-java for CVEs, install native k6, and honor skipWebUi flag"

git add inventory-service/src/main/resources/db/migration/sqlserver/V9__create_user_refresh_tokens_table.sql \
        inventory-service/src/main/java/com/smartinventory/inventory/kafka/OutboxRelayService.java \
        inventory-service/src/test/java/com/smartinventory/inventory/security/CsrfSecurityTest.java \
        web-ui/src/components/ItemDrawer.test.tsx \
        web-ui/e2e/inventory.spec.ts \
        docs/plan/GEMINI_3_6_FLASH_PENDING_WORK_GUIDE.md
git commit -m "Fix SQL Server refresh token timestamps, gate in-memory outbox relay, and harden Playwright E2E"

git push origin main
```

---

## 4. Trigger & Monitor Full `workflow_dispatch` CI Run

Because `Nightly Flash-Sale Load Test (k6)` and `Supported/Experimental Database (sqlserver)` are gated by `github.event_name == 'schedule' || github.event_name == 'workflow_dispatch'`, trigger a `workflow_dispatch` run right after pushing to `main`:

```bash
gh workflow run "Smart Inventory CI Pipeline" --ref main
gh run list --branch main --limit 5
gh run watch --exit-status
```

Confirm all jobs pass on the `workflow_dispatch` run:
- `Build & Test (Java, Python & Web UI Microservices)`
- `Certified Database (postgresql, mysql, mariadb)`
- `Supported/Experimental Database (sqlserver)` (check `oracle` & `db2` `continue-on-error` artifacts too)
- `Web UI Playwright E2E`
- `Nightly Flash-Sale Load Test (k6)`
- `Supply Chain Scan & CycloneDX SBOM (T4.6)`
- `CodeQL SAST (java-kotlin, javascript-typescript, python)`
- `Helm Lint & Rendered Manifest Assertions`

If any job still fails, inspect logs and artifacts (`playwright-report`, `k6-flash-sale-report`) immediately:

```bash
gh run view <run-id> --log-failed
```

---

## 5. Post-CI Cleanup & `docs/plan/PROGRESS.md` Update

Only **after** the `workflow_dispatch` run passes end-to-end:

1. Check for any remaining open Dependabot PRs (`gh pr list --state open`) and close/consolidate superseded ones per `.github/dependabot.yml`.
2. Record the passing GitHub Actions run ID/URL and commit SHAs in `docs/plan/PROGRESS.md`.
3. Commit and push with a plain imperative title:
   ```bash
   git add docs/plan/PROGRESS.md
   git commit -m "Record passing GitHub Actions workflow dispatch run for CI fixes"
   git push origin main
   ```
