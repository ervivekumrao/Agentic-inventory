# Gemini 3.6 Flash Execution Guide: Pending CI Fixes, Push, Workflow Monitoring, and Dependabot Triage

All Round 3 implementation commits (`6f11fe0`, `a3496a7`, `9d1b30a`, `980d71a`, `82edf11`, `fb49524`, `737b8e2`) are already on `main`. This guide covers the **current pending work** in the working tree plus triaging the 38 open Dependabot PRs (`#1`–`#38`).

Everything below requires a **WSL terminal with Git, Gradle, Node.js, Python, Docker, Helm, and GitHub CLI (`gh`)**.

---

## 0. Non-Negotiable Rules

1. **WSL Only:** Run every command (`git`, `./gradlew`, `npm`, `npx`, `python3`, `helm`, `docker`, `gh`) inside **WSL** at `/mnt/h/GitHubProjects/AgenticInventory`, never in Windows CMD or PowerShell.
2. **NO Commit Message Prefixes:** Never use Conventional Commit prefixes (`feat:`, `fix:`, `chore:`, `docs:`, `refactor:`, `style:`, `test:`, `ci:`, `build:`). Every commit title must be a plain, direct, imperative sentence starting with a capital letter.
3. **Never Stage Ignored/Generated Artifacts:** Never commit `.env`, `inventory-service/src/main/resources/static/` (generated UI bundle), `**/build/`, `node_modules/`, `.venv/`, or `__pycache__/`.
4. **Evidence Rule for `docs/plan/PROGRESS.md`:** Never mark or update any task in `docs/plan/PROGRESS.md` with CI verification claims unless you directly observed the passing output or GitHub Actions run.
5. **Do NOT Blindly Merge All 38 Dependabot PRs into `main`:** At least 9–11 of those PRs contain breaking major/API/runtime upgrades that already fail `Build & Test` or `Install Python Forecasting Service Dependencies` (details in Section 4).

---

## 1. Inspect Uncommitted Local Fixes & Run Pre-Push Checks

Check what is currently modified in the working tree:

```bash
cd /mnt/h/GitHubProjects/AgenticInventory
git status --short
git diff --stat
```

Expected uncommitted fixes on `main` (diagnosing `main` run `47436990588` failures):
- `.github/workflows/ci.yml`: fixed `aquasecurity/trivy-action@0.28.0` -> `@v0.28.0`, added `actions/setup-python@v5` + `pyyaml` to `helm-validate`, added `SPRING_KAFKA_PRODUCER_PROPERTIES_MAX_BLOCK_MS: "2000"`, excluded `*-plain.jar` when selecting boot JAR, added `/tmp/inventory-e2e.log` failure tail and `web-ui/test-results/` upload.
- `.github/workflows/release.yml`: fixed `@0.28.0` -> `@v0.28.0` and excluded `*-plain.jar` when copying release assets.
- `inventory-service/Dockerfile` & `catalog-service/Dockerfile`: excluded `*-plain.jar` during wildcard JAR selection.
- `infra/helm/smart-inventory/` (`values.yaml`, `templates/secrets.yaml`, `templates/hpa.yaml`, `templates/pdb.yaml`): fixed nil map lookups, `scaleTargetRef.name`, and `selector.matchLabels`.
- `web-ui/src/components/AddItemModal.tsx`, `web-ui/src/components/ItemDrawer.tsx`, `web-ui/src/components/AddItemModal.test.tsx`: fixed async `warehouseLocation` `<select>` race during Playwright E2E.
- `inventory-service/src/main/java/com/smartinventory/inventory/controller/AuthController.java` & `AuthControllerTest.java`: updated refresh cookie path `/api/auth` -> `/api`.
- `integration-tests/src/test/java/com/smartinventory/integration/inventory/ReconciliationIT.java`: removed redundant `@TestPropertySource` (already set in `integration-tests/src/test/resources/application.yml`).

Run local verification before committing:

```bash
./gradlew :inventory-service:buildWebUi
./gradlew :inventory-service:testWebUi
./gradlew :inventory-service:check -PskipWebUi
./gradlew :catalog-service:check
./gradlew :integration-tests:test -PskipWebUi
docker compose -f infra/docker-compose.dev.yml config -q
```

If `helm` is installed in WSL, validate the chart locally too:

```bash
helm lint infra/helm/smart-inventory
helm template smart-inventory infra/helm/smart-inventory \
  --set security.jwtSecret=ci-validation-jwt-secret-min-32-chars \
  --set security.forecastingApiKey=ci-validation-forecasting-key > /tmp/rendered-helm.yaml
```

---

## 2. Commit & Push Local `main` Fixes (Plain Imperative Titles, No Prefixes)

Stage and commit the logical groups cleanly (inspect `git status --short` between commits and never stage untracked temp files):

### Commit A: CI, Release, Dockerfile & Helm Manifest Fixes
```bash
git add .github/workflows/ci.yml \
        .github/workflows/release.yml \
        inventory-service/Dockerfile \
        catalog-service/Dockerfile \
        infra/helm/smart-inventory/values.yaml \
        infra/helm/smart-inventory/templates/secrets.yaml \
        infra/helm/smart-inventory/templates/hpa.yaml \
        infra/helm/smart-inventory/templates/pdb.yaml
git commit -m "Repair CI Trivy action tags, Helm chart rendering, and boot JAR selection"
```

### Commit B: Auth Refresh Cookie Path, Playwright Select Race & Guide Update
```bash
git add inventory-service/src/main/java/com/smartinventory/inventory/controller/AuthController.java \
        inventory-service/src/test/java/com/smartinventory/inventory/controller/AuthControllerTest.java \
        web-ui/src/components/AddItemModal.tsx \
        web-ui/src/components/ItemDrawer.tsx \
        web-ui/src/components/AddItemModal.test.tsx \
        integration-tests/src/test/java/com/smartinventory/integration/inventory/ReconciliationIT.java \
        docs/plan/GEMINI_3_6_FLASH_PENDING_WORK_GUIDE.md
git commit -m "Fix refresh cookie path, AddItemModal location race, and pending execution guide"
```

*(If `git status --short` shows any additional intended modified files from this workspace, review `git diff` first and include them in the matching commit or a dedicated commit without prefixes.)*

Push `main`:

```bash
git push origin main
```

---

## 3. Monitor `main` GitHub Actions Workflow & Diagnose Any Remaining Failures

Watch the triggered `Smart Inventory CI Pipeline` run on `main`:

```bash
gh run list --branch main --limit 5
gh run watch --exit-status
```

Pay close attention to these four potential follow-up issues on `main`:

1. **Trivy Scan Findings (`supply-chain-security`):**
   - Previously, `aquasecurity/trivy-action@0.28.0` failed at `Set up job` so Trivy never ran on `main`.
   - On PR `#10` (`trivy-action@0.36.0`), Trivy **did** run and failed at `Trivy Filesystem & Dependency Scan (HIGH/CRITICAL Gate)`.
   - If `main` fails in `supply-chain-security`, inspect the failed step logs:
     ```bash
     gh run view <run-id> --log-failed
     ```
     Either upgrade the flagged vulnerable dependency/base package or document an explicit justification + expiry date in `.trivyignore` if no fix exists / risk is mitigated.
2. **Playwright E2E (`e2e-playwright`):**
   - Verify `web-ui/e2e/inventory.spec.ts` passes cleanly. If it fails, download the uploaded `playwright-report` artifact and check the dumped `/tmp/inventory-e2e.log` tail.
3. **Intermittent `@Scheduled` Race in `inventory-service` Tests:**
   - Unrelated Dependabot PRs `#5` and `#16` failed `Build & Test` (`./gradlew check assemble`) even though `main` `737b8e2` passed.
   - Note that `integration-tests/src/test/resources/application.yml` sets `spring.task.scheduling.enabled: false`, whereas `inventory-service/src/test/resources/application.yml` does **not** — allowing `@EnableScheduling` (`OutboxRelayService.relayPendingEvents`) to run every 2s during `@SpringBootTest` tests like `OutboxDlqAndConsumerIdempotencyTest` and `ChaosResilienceTest`.
   - If `Build & Test` fails intermittently in `inventory-service` with H2/outbox contention, add `spring.task.scheduling.enabled: false` to `inventory-service/src/test/resources/application.yml` (individual tests already call `relayPendingEvents()` explicitly).
4. **Nightly Workflows (Optional Manual Trigger Check):**
   ```bash
   gh workflow run ci.yml --ref main
   ```
   Confirm `test-supported-databases` (`sqlserver`, `oracle`, `db2`) and `flash-sale-load-test` (`k6-flash-sale.js`) behave as expected.

---

## 4. Triage the 38 Open Dependabot PRs (`#1`–`#38`) Safely

**Do NOT merge all 38 PRs into `main`.** They fall into two groups:

### Group A — Breaking / Incompatible Major Upgrades (Close or Defer)
These PRs fail compilation/tests/installs on their own and must **not** be merged blindly into `main`:
- **Web UI breaking major bumps:**
  - `#15` `@tanstack/react-table` `8.21.3 -> 9.3.1`
  - `#29` `@vitejs/plugin-react` `4.7.0 -> 6.3.0`
  - `#35` `recharts` `2.15.4 -> 3.11.3`
- **Java / Gradle breaking bumps:**
  - `#6` `io.github.resilience4j:resilience4j-spring-boot3` `2.3.0 -> 2.4.0`
  - `#21` `grpc` `1.63.0 -> 1.86.0`
  - `#26` `zookeeper` `3.9.3 -> 3.10.0` (breaks both `Build & Test` and CodeQL `Autobuild`)
  - `#33` `protobuf` `3.25.5 -> 4.36.2`
- **Python incompatibility on Python 3.11:**
  - `#14` `numpy` `>=1.26.0 -> >=2.5.5`
- **Docker runtime major bumps (validate intentionally in separate PRs later):**
  - `#1` `python:3.15-slim` (`forecasting-service/Dockerfile`)
  - `#3` & `#4` `eclipse-temurin:25-jre-jammy` (`catalog-service/Dockerfile`, `inventory-service/Dockerfile`)

Close unwanted breaking major bumps (or tell Dependabot to ignore those major versions):

```bash
for pr in 1 3 4 6 14 15 21 26 29 33 35; do
  gh pr close "$pr" --comment "Closing incompatible major upgrade; pinned intentionally on main."
done
```

### Group B — Consolidate Future Dependabot Updates & Batch-Test Remaining Safe PRs
1. **Recommended:** Add `groups` (for `minor` and `patch` updates) and `ignore` rules (for unwanted major versions) in `.github/dependabot.yml` on `main`. Dependabot will automatically close/replace noisy individual PRs with grouped PRs.
2. **If testing remaining compatible PRs (`#2`, `#5`, `#7`–`#13`, `#16`–`#20`, `#22`–`#25`, `#27`, `#28`, `#30`–`#32`, `#34`, `#36`–`#38`) together:**
   - **Never** merge them straight into `main`.
   - Once `main` is green, create a temporary **staging branch** from `main` (e.g., `git checkout -b deps/batch-compatible-updates origin/main`), merge only the safe non-breaking Dependabot branches in small ecosystem batches (GitHub Actions -> Python -> Gradle -> Web UI), push that staging branch to run CI (temporarily match `feature/**` or open a single draft PR against `main`), and merge to `main` **only after** the combined staging PR passes all CI checks.
   - Then close superseded individual Dependabot PRs (`gh pr close <num>`), or let Dependabot auto-close them once merged.
   - *(Note on `#10` `aquasecurity/trivy-action` `0.28.0 -> 0.36.0`: test only after `main`'s `@v0.28.0` Trivy scan is green so you can separate repo CVE findings from action version changes.)*

---

## 5. Final `docs/plan/PROGRESS.md` Update

Once `main` CI (`build-and-test`, `test-certified-databases`, `e2e-playwright`, `helm-validate`, `supply-chain-security`, `codeql-analysis`) passes end-to-end:

1. Record the passing GitHub Actions run ID/URL and final commit SHAs in `docs/plan/PROGRESS.md`.
2. Commit with a plain imperative message (no prefixes):
   ```bash
   git add docs/plan/PROGRESS.md
   git commit -m "Record passing GitHub Actions CI run for main fixes"
   git push origin main
   ```
