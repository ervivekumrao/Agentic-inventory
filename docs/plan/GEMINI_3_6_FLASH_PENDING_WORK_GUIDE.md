# Gemini 3.6 Flash Execution Guide: Pending Web UI CVE Fix, Local Verification, Push, CI Monitoring, and Dependabot Triage

All Round 3 commits through `09222ee` are on `main`, and the root causes of all 4 failing GitHub Actions jobs on `main` (`Helm Lint & Rendered Manifest Assertions`, `Supply Chain Scan & CycloneDX SBOM (T4.6)`, `Certified Database (mysql)`, and `Web UI Playwright E2E`) have been diagnosed and patched in the working tree.

One dependency fix (`html2pdf.js@^0.14.0` / `jspdf@^4.x` in `web-ui/`) still requires updating `web-ui/package-lock.json` via `npm install` in **WSL** before committing, followed by full WSL verification (including `trivy` + `helm` + Docker MySQL + Playwright), committing without prefixes, pushing to `main`, monitoring Actions, and cleaning up the 38 open Dependabot PRs.

---

## 0. Non-Negotiable Rules

1. **WSL Only:** Run every command (`git`, `./gradlew`, `npm`, `npx`, `python3`, `trivy`, `helm`, `docker`, `gh`) inside **WSL** at `/mnt/h/GitHubProjects/AgenticInventory`, never in Windows CMD or PowerShell.
2. **NO Commit Message Prefixes:** Never use Conventional Commit prefixes (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `style:`, `test:`, `ci:`, `build:`). Every commit title must be a plain, direct, imperative sentence starting with a capital letter.
3. **Never Stage Ignored/Generated Artifacts:** Never commit `.env`, `inventory-service/src/main/resources/static/` (generated UI bundle), `**/build/`, `node_modules/`, `.venv/`, `sbom-*.cdx.json`, or `__pycache__/`.
4. **Evidence Rule for `docs/plan/PROGRESS.md`:** Never mark or update any task in `docs/plan/PROGRESS.md` with CI verification claims unless you directly observed the passing output or GitHub Actions run.
5. **Do NOT Blindly Merge All 38 Dependabot PRs (`#1`–`#38`) into `main`:** At least 11 PRs contain breaking major/API/runtime upgrades that fail `Build & Test` or Python 3.11 dependency installation (see Section 5).

---

## 1. Summary of Working-Tree Fixes Already Applied & Verified Locally

Before continuing, verify `git status --short`:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory
git status --short
```

Already applied and verified with Gradle (`:catalog-service:check`, `:inventory-service:test` 333 passed + JaCoCo 70% gate, `:integration-tests:test -PskipWebUi` 17 passed, `:inventory-service:testWebUi`, `:verifyProtoParity`):

- **Helm Rendering Fix:** `infra/helm/smart-inventory/templates/_helpers.tpl` removed trailing `-` on `{{- if .Chart.AppVersion }}` and `{{- end }}` so `app.kubernetes.io/version` and `app.kubernetes.io/managed-by` render on separate lines.
- **Trivy Action & Dependency Hardening:**
  - `.github/workflows/ci.yml` (5 places) & `.github/workflows/release.yml` (1 place) updated `aquasecurity/trivy-action@v0.28.0` -> `@v0.36.0` (older tags removed upstream).
  - `gradle/libs.versions.toml` & `build.gradle.kts` bumped `spring-boot` `3.4.7` -> `3.5.16`, pinned `tomcat.version = "10.1.62"`, and bumped `commons-lang3` (`3.22.0`), `commons-compress` (`1.28.0`), `commons-io` (`2.22.0`), `commons-beanutils` (`1.11.0`), `jose4j` (`0.9.7`), `zstd-jni` (`1.6.0-1`), `snappy-java` (`1.1.10.12`).
  - `inventory-service/Dockerfile`, `catalog-service/Dockerfile`, and `forecasting-service/Dockerfile` added `apt-get upgrade -y` to patch OS CVEs in base images.
- **Playwright E2E Race Fixes:**
  - `web-ui/src/api/client.ts` & `web-ui/src/context/AuthContext.tsx` stopped 401 responses on `/api/v1/auth/(me|refresh|login|logout|csrf)` from firing `auth:unauthorized`, preventing an in-flight `/auth/refresh` during session restoration from wiping out a fresh login, plus added unit test coverage in `web-ui/src/api/client.test.ts`.
  - `web-ui/src/components/InventoryTable.tsx` added a monotonic `fetchRequestIdRef` guard so stale unfiltered requests cannot overwrite filtered search results.
  - `.github/workflows/ci.yml` (`e2e-playwright` & `flash-sale-load-test`) switched readiness probe to `/actuator/health/readiness` and set `APP_MESSAGING_PROVIDER: in-memory` so `OutboxRelayService` does not stall on unavailable `localhost:9092`.
- **Certified Database Concurrency Fixes:**
  - `integration-tests/src/test/resources/application.yml` raised Hikari `maximum-pool-size: 60` and `connection-timeout: 30000` for 50-thread bursts.
  - `UnitPoolSkipLockedAllocator.java` added bounded contention retries (`MAX_CONTENTION_RETRIES = 25`) when `countBySkuAndStatus(sku, "AVAILABLE") > 0`.
  - `InventoryReservationConcurrencyIntegrationTest.java` & `CrossDatabaseInvariantTest.java` increased `doneLatch.await` to 60s and propagated worker-thread exceptions to the main test thread.
  - `inventory-service/src/test/resources/application.yml` disabled background `@Scheduled` tasks (`spring.task.scheduling.enabled: false`).
- **Dependabot Consolidation:** `.github/dependabot.yml` added grouped minor/patch updates and `ignore` rules for incompatible major versions.

---

## 2. Run Required WSL Updates & Full Pre-Push Verification

### Step 2.1: Upgrade `html2pdf.js` (Patches `jspdf@3.0.4` CRITICAL/HIGH CVEs & XSS)
Update `web-ui/package.json` and `web-ui/package-lock.json` together in WSL:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory/web-ui
npm install html2pdf.js@^0.14.0
npx tsc --noEmit
npx vitest run --coverage
npm run build
```

Verify `jspdf` in `web-ui/package-lock.json` is `>= 4.2.1` (not `3.0.4`):

```bash
grep -A2 '"node_modules/jspdf"' package-lock.json
```

### Step 2.2: Run Trivy Filesystem & Image Scans Locally in WSL
If `trivy` is not yet installed in WSL, install it or run it via the official Aqua container image:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory
./gradlew :inventory-service:bootJar :catalog-service:bootJar -PskipWebUi
```

Run Trivy filesystem scan matching `ci.yml`:

```bash
docker run --rm -v "$(pwd)":/workspace aquasec/trivy:0.70.0 fs \
  --severity CRITICAL,HIGH --ignore-unfixed --exit-code 1 \
  --ignorefile /workspace/.trivyignore /workspace
```

If Trivy reports any remaining unfixed-by-lockfile HIGH/CRITICAL CVEs:
1. First try upgrading the direct/transitive dependency (e.g., `pip` package in `forecasting-service/requirements.txt` or `libs.versions.toml` / `npm update`).
2. Only if no upstream fix exists or a false positive occurs, add the CVE ID with `exp:YYYY-MM-DD` and a rationale comment in `.trivyignore`.

Optionally build and scan all 3 Docker images locally too:

```bash
docker build -t smart-inventory/inventory-service:ci inventory-service/
docker build -t smart-inventory/catalog-service:ci catalog-service/
docker build -t smart-inventory/forecasting-service:ci forecasting-service/

for img in inventory-service catalog-service forecasting-service; do
  docker run --rm -v /var/run/docker.sock:/var/run/docker.sock \
    -v "$(pwd)/.trivyignore":/.trivyignore \
    aquasec/trivy:0.70.0 image --severity CRITICAL,HIGH --ignore-unfixed \
    --ignorefile /.trivyignore --exit-code 1 "smart-inventory/${img}:ci"
done
```

### Step 2.3: Run Helm, Gradle, Python, and Certified MySQL Integration Tests

```bash
cd /mnt/h/GitHubProjects/AgenticInventory

# 1. Helm chart lint & YAML parse check
helm lint infra/helm/smart-inventory
helm template smart-inventory infra/helm/smart-inventory \
  --set security.jwtSecret=ci-validation-jwt-secret-min-32-chars \
  --set security.forecastingApiKey=ci-validation-forecasting-key > /tmp/rendered-helm.yaml
python3 -c "import pathlib, yaml; docs = [d for d in yaml.safe_load_all(pathlib.Path('/tmp/rendered-helm.yaml').read_text()) if d]; print('Rendered docs:', len(docs))"

# 2. Full Gradle build, tests, JaCoCo 70% gate, Web UI build & vitest, proto parity
./gradlew check assemble --stacktrace

# 3. Python proto parity & pytest (>= 70% coverage)
python3 scripts/check_proto_parity.py
(cd forecasting-service && python3 -m pytest app/ --cov=app --cov-fail-under=70)

# 4. Certified MySQL integration suite (Docker Desktop WSL integration must be running)
./gradlew :integration-tests:test -PdbMatrix=mysql -DrequireDocker=true --stacktrace
```

---

## 3. Commit & Push to `main` (Plain Imperative Titles, ZERO Prefixes)

Verify `git status --short` first and confirm no generated/untracked artifacts (`inventory-service/src/main/resources/static/`, `sbom-*.cdx.json`, etc.) are staged.

### Commit A: CI Workflows, Dependabot Consolidation, Helm & Dockerfiles
```bash
git add .github/workflows/ci.yml \
        .github/workflows/release.yml \
        .github/dependabot.yml \
        infra/helm/smart-inventory/templates/_helpers.tpl \
        inventory-service/Dockerfile \
        catalog-service/Dockerfile \
        forecasting-service/Dockerfile
git commit -m "Update Trivy action to v0.36.0, fix Helm label rendering, and harden Dependabot and Docker builds"
```

### Commit B: Spring Boot, Tomcat & Dependency Security Hardening
```bash
git add gradle/libs.versions.toml \
        build.gradle.kts \
        web-ui/package.json \
        web-ui/package-lock.json
git commit -m "Upgrade Spring Boot, Tomcat, Java libraries, and html2pdf.js to patch HIGH and CRITICAL CVEs"
```
*(If `.trivyignore` or `forecasting-service/requirements.txt` was also updated during Step 2.2, include them in Commit B.)*

### Commit C: Reservation Concurrency & Web UI E2E Race Fixes
```bash
git add inventory-service/src/main/java/com/smartinventory/inventory/service/reservation/UnitPoolSkipLockedAllocator.java \
        inventory-service/src/test/resources/application.yml \
        integration-tests/src/test/resources/application.yml \
        integration-tests/src/test/java/com/smartinventory/integration/inventory/InventoryReservationConcurrencyIntegrationTest.java \
        integration-tests/src/test/java/com/smartinventory/integration/inventory/CrossDatabaseInvariantTest.java \
        web-ui/src/api/client.ts \
        web-ui/src/api/client.test.ts \
        web-ui/src/context/AuthContext.tsx \
        web-ui/src/components/InventoryTable.tsx \
        docs/plan/GEMINI_3_6_FLASH_PENDING_WORK_GUIDE.md
git commit -m "Fix reservation pool contention retries, Hikari test timeouts, and Web UI auth and table races"
```

Push to `main`:

```bash
git push origin main
```

---

## 4. Monitor `main` GitHub Actions Run

Watch the triggered run on `main`:

```bash
gh run list --branch main --limit 5
gh run watch --exit-status
```

Verify ALL jobs pass:
- `Build & Test (Java, Python & Web UI Microservices)`
- `Certified Database (postgresql)`
- `Certified Database (mysql)`
- `Certified Database (mariadb)`
- `Web UI Playwright E2E`
- `Supply Chain Scan & CycloneDX SBOM (T4.6)`
- `CodeQL SAST (java-kotlin, javascript-typescript, python)`
- `Helm Lint & Rendered Manifest Assertions`

If any job fails, inspect with:

```bash
gh run view <run-id> --log-failed
```

---

## 5. Triage & Clean Up the 38 Open Dependabot PRs (`#1`–`#38`)

**Do NOT merge all 38 PRs into `main`.** Now that `main` has `.github/dependabot.yml` with grouped minor/patch updates and major-version ignores, plus the upgraded Spring Boot / Java / `html2pdf.js` baseline:

### Step 5.1: Close Incompatible Breaking Major Upgrades
Close the 11 breaking major/API/runtime PRs immediately:

```bash
for pr in 1 3 4 6 14 15 21 26 29 33 35; do
  gh pr close "$pr" --comment "Closing incompatible major upgrade; pinned intentionally via .github/dependabot.yml."
done
```

Breakdown of closed breaking PRs:
- `#1` `python:3.15-slim`, `#3` & `#4` `eclipse-temurin:25-jre-jammy` (major base runtime jumps)
- `#6` `resilience4j-spring-boot3` `2.4.0`, `#21` `grpc` `1.86.0`, `#26` `zookeeper` `3.10.0`, `#33` `protobuf` `4.36.2` (compile/CodeQL failures)
- `#14` `numpy >= 2.5.5` (breaks Python 3.11 forecasting dependencies)
- `#15` `@tanstack/react-table` `9.3.1`, `#29` `@vitejs/plugin-react` `6.3.0`, `#35` `recharts` `3.11.3` (major Web UI API changes)

### Step 5.2: Handle Remaining Compatible PRs (`#2`, `#5`, `#7`–`#13`, `#16`–`#20`, `#22`–`#25`, `#27`, `#28`, `#30`–`#32`, `#34`, `#36`–`#38`)
- Wait for Dependabot to auto-close PRs already superseded by `main` (such as `#10` `trivy-action@v0.36.0`, `commons-lang3`, `commons-compress`, `commons-io`, `commons-beanutils`, `jose4j`, `zstd-jni`, `snappy-java`, `spring-boot`).
- For any remaining open minor/patch PRs (`actions/*`, `gradle/*`, `npm/*`, `pip/*`), **never** merge them one-by-one into `main` blindly. Instead:
  - Let `.github/dependabot.yml` generate clean grouped PRs on the next weekly schedule (or trigger via `@dependabot recreate`), **OR**
  - Create a single staging branch `deps/batch-compatible-updates` from `main`, merge the remaining desired compatible PR branches on that staging branch, verify `./gradlew check assemble` + `pytest` + `trivy` locally and in a single PR against `main`, then close the superseded individual PRs.

---

## 6. Final `docs/plan/PROGRESS.md` Update

Only **after** `main` passes all GitHub Actions jobs end-to-end:

1. Append the verified passing run ID/URL and commit SHAs to `docs/plan/PROGRESS.md`.
2. Commit and push with a plain imperative message (no prefixes):
   ```bash
   git add docs/plan/PROGRESS.md
   git commit -m "Record passing GitHub Actions CI run and Dependabot cleanup"
   git push origin main
   ```
