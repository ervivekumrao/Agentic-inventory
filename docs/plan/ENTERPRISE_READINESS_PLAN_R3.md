# Smart Inventory: Round 3 Plan (for a small coding agent, e.g. Gemini "lite")

> Place at `docs/plan/ENTERPRISE_READINESS_PLAN_R3.md`.
> It **extends** `ENTERPRISE_READINESS_PLAN.md`; it does not replace it. Where a card here says "spec: T3.1", open that card in the old plan and follow it.
> Written after an audit of the repository as uploaded on 2026-12-04. Every finding below has a grep or file that proves it. If a finding no longer holds when you start, say so in `PROGRESS.md` and skip the card.

---

## 0. Why Round 3 exists (audit result, read this once)

1. **Phases 0, 1 and 2 of the old plan are largely real.** Dialect-backed skip-locked DAO, `AUTO | UNIT_POOL_SKIP_LOCKED | COUNTER` strategy, vendor Flyway folders, Testcontainers matrix, Add Item modal, CSV wizard, item drawer, suppliers and PO forms all exist in the source.
2. **Phases 3 to 7 of the old plan have not been started.** Evidence (zero hits in main code): `Idempotency-Key`, `deleted_at`, `created_by`, `IMPORT_ADJUSTMENT`, `Content-Security-Policy`, `resilience4j`, OpenTelemetry, `problem+json`, `/api/v1`, webhooks, k6, cosign, OIDC, CodeQL/Trivy/CycloneDX. `SecurityConfig.java` still calls `.csrf(AbstractHttpConfigurer::disable)`. Seed users still default to `admin123` etc.
3. **Some rows marked COMPLETED in `PROGRESS.md` are false.** Rows F1 to F5 claim an HttpOnly cookie session with the access token held in memory. In the code: `web-ui/src/api/client.ts` and `web-ui/src/context/AuthContext.tsx` still read and write `localStorage['smart_inventory_jwt']`, and neither file references a refresh call or `credentials: 'include'`. Only the backend half exists (`AuthController` sets a refresh cookie). **Lesson for every task below: a task is done only when its Verify output is pasted into `PROGRESS.md`.**
4. **The README is stale in both directions.** It still says RM-1 to RM-8 are "next" although `PROGRESS.md` marks them done, it links to `docs/plan/REVIEW_AND_REMEDIATION.md` (file does not exist), and its Mermaid diagrams are unreadable in light mode (section 2).
5. **The database "capability probe" does not probe.** `DbCapabilityProbe.evaluateCapabilities` only matches the JDBC product name and version. It never executes a skip-locked statement, so an unusual build, fork or proxy is misclassified. Oracle and DB2 SQL has never run (CI jobs are `continue-on-error`).
6. **"Add inventory UI" exists but is easy to miss** (section 3).
7. **The navbar badge says "v1.0 Enterprise"** (`Navbar.tsx` line about 104). That claim is not yet earned. Remove it in R3-A3 and restore it only when section 8 exit criteria are met.

---

## 1. Operating rules (read before every task)

Same as old plan section 0, plus these changes learned from the audit:

1. **Evidence rule.** To mark a task COMPLETED, paste into `PROGRESS.md` the last 15 lines of each Verify command's output and the commit hash. No pasted output means the row stays `IN PROGRESS`.
2. **Read-back rule.** After finishing a card, re-open each file you changed and confirm the change is really there (`grep -n` the key line). Do not rely on memory of what you wrote.
3. **Never mark a task done because "it already exists."** If you believe a card is already satisfied, write the grep that proves it and its output.
4. One task = one branch = a few commits. Max 5 source files per commit. Plain imperative commit titles, **no** `feat:`/`fix:` prefixes (see `.gemini/rules.md`).
5. WSL only for Gradle, npm, Python, containers.
6. Never edit an applied Flyway migration. New migration = same version number in **all five** vendor folders (`postgresql/`, `mysql/`, `sqlserver/`, `oracle/`, `db2/`). Note the vendor folders use a baseline V1 that already contains PostgreSQL V1 to V7 content; a new PostgreSQL V10 must become V10 in each vendor folder.
7. Never weaken or delete a test to get green. Never claim a database is supported unless a test executed it.
8. **Two-strike rule.** Two failed honest attempts: write the blocker into `PROGRESS.md` and stop.
9. **Ask the human** (write the question, stop) before: choosing a licence, deleting a component, changing a public API contract, enabling a new reservation strategy by default, or changing authentication behaviour beyond what a card says.

Standard verify commands:

```bash
./gradlew :inventory-service:test
./gradlew :integration-tests:test -PdbMatrix=postgresql -DrequireDocker=true
cd web-ui && npm ci && npm test && npm run build
cd forecasting-service && python -m pytest app/        # only if touched
```

Effort: **S** < 1 h, **M** half a day, **L** a day or more.

---

## 2. Block A: truth and documentation (do first, in this order)

### R3-A1 Truth audit of PROGRESS.md (M)

**Read first:** `docs/plan/PROGRESS.md`, `web-ui/src/api/client.ts`, `web-ui/src/context/AuthContext.tsx`, `inventory-service/.../controller/AuthController.java`, `config/SecurityConfig.java`.

**Do:**
1. For rows **F1 to F5** run these and record the output in `PROGRESS.md`:
   ```bash
   grep -n "localStorage" web-ui/src/api/client.ts web-ui/src/context/AuthContext.tsx
   grep -n "csrf" inventory-service/src/main/java/com/smartinventory/inventory/config/SecurityConfig.java
   grep -n -E "credentials|/api/auth/refresh" web-ui/src/api/client.ts web-ui/src/context/AuthContext.tsx
   ```
2. If `localStorage` still holds the JWT or CSRF is disabled, change those rows to `REOPENED` and add a new row `R3-F` pointing at old-plan card **T4.2** (it is the spec; implement it after R3-A3).
3. For every other row marked COMPLETED with the note "Verified" or "Confirmed" and no code change (D4, D6, D8, E1, E5), find one test or command that proves it. If none exists, change the row to `UNVERIFIED` and add a one-line test task under Block D.
4. Add a **Status key** at the top of `PROGRESS.md`: `COMPLETED` (output pasted), `UNVERIFIED`, `REOPENED`, `IN PROGRESS`, `BLOCKED`.

**Verify:** `PROGRESS.md` has no `COMPLETED` row without a commit hash or pasted output.

### R3-A2 Fix the README flowcharts (M)

**Symptom reported:** text in the flowcharts is hidden, mostly on the left.

**Root cause found (reproduced by rendering the six diagrams with Mermaid CLI):**

| Problem | Where | Effect |
|---|---|---|
| A dark-theme `%%{init: ...}%%` block (`themeVariables` such as `signalTextColor:#E2E8F0`, `labelTextColor`, `noteTextColor`, `actorTextColor`) is pasted into **all six** diagrams | every `mermaid` block in `README.md` | On a light page the sequence-diagram message labels are pale grey on near-white and effectively invisible; in dark mode the same variables fight GitHub's own theme |
| `rect rgba(...)` coloured bands in the sequence diagram | "Reservation flow" | Light text on light bands |
| `fontFamily: 'Inter, Segoe UI...'` | init block | GitHub does not load Inter. Mermaid measures label width with one font and draws with another, so text overflows its box and is clipped at the edge (this is the "hidden on the left" effect on narrow boxes and edge labels) |
| `direction LR/TB` inside subgraphs that have edges to outside nodes | Architecture diagram | Mermaid ignores it and lays the cluster out vertically (a tall narrow column) |
| Long edge labels with commas, e.g. `PostgreSQL 9.5+, MySQL 8+, MariaDB 10.6+, SQL Server` | strategy flowchart | Wrap into a clipped box |

Note: my headless renderer reproduced the low-contrast text; it did **not** reproduce left-edge clipping, so the font-mismatch explanation is the most likely cause on GitHub but must be confirmed by step 6.

**Rules for every Mermaid block in this repo (add to `docs/README.md` under "Diagram rules"):**
1. **No `%%{init ...}%%` block. No `fontFamily`. No `themeVariables`.** Let GitHub pick the light or dark theme.
2. Every `classDef` sets **both** `fill` and `color` (text), so node text never depends on the theme.
3. Every `subgraph` gets an explicit `style ID fill:...,stroke:...,color:...` line (a light fill with dark text works in both themes).
4. No `rect rgba(...)` in sequence diagrams. Use `Note over` only.
5. No `direction` line inside a subgraph that has edges to the outside.
6. Labels: max about 28 characters per line; break with `<br/>`; edge labels max 3 words, no commas.
7. At most about 12 nodes per diagram. Split bigger ones.

**Do:**
1. Create `docs/diagrams/` and move each Mermaid source to `docs/diagrams/<name>.mmd` (`architecture`, `reservation-flow`, `strategy-selection`, `reservation-lifecycle`, `ci-pipeline`, `roadmap`).
2. Rewrite each source following the rules. These two are tested; copy them exactly:

`architecture.mmd`

```mermaid
flowchart TB
    subgraph CLIENTS["Clients"]
        UI["React web UI"]:::client
        MCPC["MCP clients"]:::client
        OPS["Operators and CI"]:::client
    end

    subgraph INV["inventory-service :8081"]
        EDGE["JWT auth, RBAC, CORS<br/>admission control"]:::edge
        CORE["REST controllers<br/>and services"]:::core
        SEL{"AllocatorSelector"}:::select
        POOL["UNIT_POOL_SKIP_LOCKED"]:::pool
        CNT["COUNTER<br/>basic mode"]:::counter
        DBL["QueryDialect + Flyway<br/>vendor folders"]:::db
        OUT["Outbox relay"]:::core
        AIO["AI orchestration"]:::ai
        EDGE --> CORE --> SEL
        SEL --> POOL --> DBL
        SEL --> CNT --> DBL
        CORE --> OUT
        CORE --> AIO
    end

    subgraph COMP["Companion services"]
        CAT["catalog-service :8082"]:::svc
        FC["forecasting-service :8083"]:::ai
        MG[("MongoDB")]:::data
        CAT --> MG
    end

    subgraph DATA["Data and platform"]
        RDB[("Relational DB")]:::data
        KF[["Kafka"]]:::data
        PR["Prometheus + Grafana"]:::data
    end

    CLIENTS -->|"REST + JWT"| EDGE
    DBL -->|"JDBC"| RDB
    OUT -->|"events"| KF
    CORE -->|"metrics"| PR
    AIO -->|"gRPC / HTTP"| FC
    CORE -->|"gRPC"| CAT

    classDef client fill:#E2E8F0,stroke:#475569,color:#0F172A
    classDef edge fill:#FDE68A,stroke:#B45309,color:#1C1917
    classDef core fill:#BAE6FD,stroke:#0369A1,color:#0C4A6E
    classDef select fill:#C7D2FE,stroke:#4338CA,color:#1E1B4B
    classDef pool fill:#A7F3D0,stroke:#047857,color:#022C22
    classDef counter fill:#FED7AA,stroke:#C2410C,color:#431407
    classDef db fill:#BFDBFE,stroke:#1D4ED8,color:#172554
    classDef ai fill:#DDD6FE,stroke:#6D28D9,color:#2E1065
    classDef svc fill:#99F6E4,stroke:#0F766E,color:#042F2E
    classDef data fill:#F1F5F9,stroke:#334155,color:#0F172A
    style CLIENTS fill:#F8FAFC,stroke:#94A3B8,color:#0F172A
    style INV fill:#F8FAFC,stroke:#94A3B8,color:#0F172A
    style COMP fill:#F8FAFC,stroke:#94A3B8,color:#0F172A
    style DATA fill:#F8FAFC,stroke:#94A3B8,color:#0F172A
```

`reservation-flow.mmd`

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant A as Admission control
    participant S as ReservationService
    participant L as Allocator
    participant DB as Database
    participant K as Kafka

    Note over C,DB: Reserve (idempotent on reservationId)
    C->>A: POST /api/inventory/reservations/reserve
    A-->>C: 429 + Retry-After when congested
    A->>S: admitted
    S->>L: allocate(sku, qty)
    L->>DB: lock units with SKIP LOCKED (dialect SQL)
    DB-->>L: locked rows (refill from ledger if short)
    L-->>S: reserved
    S->>DB: save header with allocation_strategy and TTL
    S-->>C: 201 Created

    Note over C,K: Claim after payment (dispatch on stored strategy)
    C->>S: POST .../claim/{id}
    S->>L: claim(id)
    S->>DB: ledger row, outbox row, stock decrement
    S-->>C: 200 OK
    DB-)K: outbox relay publishes (at least once)

    Note over S,DB: Reaper frees expired reservations every 15 s (ShedLock)
```

3. Rewrite the other four the same way. For the strategy flowchart, shorten edge labels to `Skip-locked OK`, `Oracle / DB2`, `No skip-locked`. Update its first node to say `DbCapabilityProbe` and, after R3-C1, `executes a test query` instead of `product + version`.
4. Render every source in **both** themes and look at the images:
   ```bash
   npx -y @mermaid-js/mermaid-cli -i docs/diagrams/architecture.mmd -o /tmp/arch-light.png -t default -b white -w 1300
   npx -y @mermaid-js/mermaid-cli -i docs/diagrams/architecture.mmd -o /tmp/arch-dark.png  -t dark -b "#0d1117" -w 1300
   ```
   (If the sandbox has no Chrome, pass `-p puppeteer.json` with `{"args":["--no-sandbox"]}`.) Open each PNG. Every label must be fully visible and readable in both. If your tooling cannot view images, say so in `PROGRESS.md` and ask the human to do step 6.
5. Put the rendered SVGs in `docs/assets/diagrams/<name>-light.svg` and `-dark.svg` and add `scripts/render_diagrams.sh` that regenerates them. In `README.md` embed **the images** with a light/dark switch, and keep the Mermaid source in a collapsed block for editing:
   ```html
   <picture>
     <source media="(prefers-color-scheme: dark)"  srcset="docs/assets/diagrams/architecture-dark.svg">
     <img alt="Architecture: clients, inventory-service, companion services, data" src="docs/assets/diagrams/architecture-light.svg" width="100%">
   </picture>
   ```
   Reason: a pre-rendered SVG cannot be re-laid-out by GitHub's renderer, so font-measurement clipping is impossible.
6. Push the branch and open the README on GitHub in light mode, dark mode and a phone-width window. Record the result in `PROGRESS.md`.

**Done when:** all six diagrams are readable in both themes; `grep -n "%%{init" README.md docs/diagrams/*.mmd` returns nothing.

### R3-A3 Sync README and docs with reality (M)

**Read first:** `README.md`, `docs/plan/PROGRESS.md`, `docs/adr/README.md`.

**Do:**
1. Remove or replace every link to `docs/plan/REVIEW_AND_REMEDIATION.md` (lines about 121, 643, 718). Point to `PROGRESS.md`.
2. Update **Database support** table: statuses come only from the latest green CI run. PostgreSQL, MySQL, MariaDB = "CI on every PR"; SQL Server = "nightly"; Oracle and DB2 = "nightly, may fail". Link the CI run.
3. Rewrite **Known limitations** and **Project status** so each line is true today: delete items that PROGRESS.md shows fixed (RM-1 to RM-7, A1 to A6) **only after** you confirm with a grep or test; keep the open items (cookie session/CSRF until R3-F is done, default passwords, no CSP/HSTS, CSV import writes absolute quantities until T3.2).
4. Delete the mention of `scripts/debug_login.py` if the file is absent (`ls scripts | grep debug`).
5. Update the **Roadmap** diagram and table to Round 3.
6. In `web-ui/src/components/Navbar.tsx` replace the `v1.0 Enterprise` badge text with `v1.0`. Update any test that asserts it.
7. Add a README section **"Where do I add inventory?"** (text in R3-B1).

**Verify:** `grep -rn "REVIEW_AND_REMEDIATION" . --include=*.md` returns nothing; `npm test` passes.

### R3-A4 Repo hygiene (S) (spec: T7.4)

`forecasting-service/app/__pycache__/*.pyc` is in the archive; `.gitignore` must exclude `__pycache__/`, `*.pyc`; run `git rm -r --cached forecasting-service/app/__pycache__`. Document where `intent_classifier.joblib` comes from (`train_classifier.py`), or move it to Git LFS after asking the human.

---

## 3. Block B: "I cannot find where to add inventory" (UI)

**Finding.** The source has `AddItemModal.tsx`, `CsvImportWizard.tsx`, `ItemDrawer.tsx`, `NewSupplierModal.tsx`, `NewPoModal.tsx`. The **Add Item** and **Import CSV** buttons live on the **Inventory** tab (`InventoryTable.tsx`, lines about 364 to 460), not on the dashboard. There are three realistic reasons a person sees nothing:

1. **No built bundle.** The React build output is git-ignored (`inventory-service/src/main/resources/static/` holds only `templates/`). If you run an old jar, or run Gradle with `-PskipWebUi`, you get an old or missing UI. The startup log line from `UiBundleStartupCheck` says so.
2. **Wrong role.** `RolePermissionMatrix` gives `inventory:create` to ADMIN, MANAGER and ENTRY_OPERATOR only. Logging in as `viewer` shows the buttons disabled. `inventory:import` is MANAGER and ADMIN only.
3. **Wrong tab.** Nothing on the dashboard or the first screen points to "Add".

I did not run the UI in this audit; these are conclusions from the source. R3-B1 makes all three impossible to miss.

### R3-B1 Make Add / Import unmissable (M)

**Read first:** `web-ui/src/components/InventoryTable.tsx`, `InventoryDashboard.tsx`, `Navbar.tsx`, `hooks/useCan.ts`, `README.md` ("Web interface").

**Do:**
1. Dashboard: when total items is 0, show an empty-state card with two buttons, **Add your first item** and **Import CSV**, which switch to the Inventory tab and open the modal (reuse the existing `?add=1` query-parameter listener). Disabled buttons keep the role tooltip.
2. Navbar: next to the user avatar show the role name (for example `Operator`). Clicking the avatar menu shows "Your permissions" as a short list built from `user.permissions`.
3. Navbar: for users with `inventory:create`, add a `+ New item` button visible on every tab.
4. README: add "Where do I add inventory?" with the role table, the sentence "Sign in as `operator` or `manager`; `viewer` is read-only", and the build command `cd web-ui && npm ci && npm run build` for UI-only changes.
5. If `static/index.html` is missing, `UiBundleStartupCheck` must also log the exact fix command (check it does; add if not).

**Verify:** `npm test`; new RTL tests for the empty state and the navbar button (viewer: disabled with tooltip; operator: enabled).
**Done when:** a fresh `./gradlew :inventory-service:bootRun`, login as `operator`, reaches the Add Item modal in at most 2 clicks.

### R3-B2 Playwright in CI (S)

`web-ui/e2e/inventory.spec.ts` exists but is not in `.github/workflows/ci.yml`. Add a job: build the UI, start the stack from `infra/compose.dev.yml` (or `bootRun` with PostgreSQL service), `npx playwright install --with-deps chromium`, `npx playwright test`. Upload the HTML report as an artifact.
**Verify:** job green on a PR; the spec covers viewer-disabled and operator-adds-item.

### R3-B3 Item drawer: per-location view and transfers (L) (spec: T3.4)

Do after R3-D (Block D) item 3.

---

## 4. Block C: databases without SKIP LOCKED (wide adoption)

**What is already decided and built (ADR 0021, 0025):** `AUTO` picks the skip-locked unit pool when the database supports it, else the `COUNTER` strategy (one atomic conditional `UPDATE`). Each reservation stores its strategy, so a switch never strands a reservation. The outbox relay does not need skip-locked (ShedLock).

**What still limits adoption:**

| Gap | Why it matters |
|---|---|
| Probe does not execute SQL (finding 5) | Misclassifies unusual engines; "supported" is a name match, not a fact |
| Oracle and DB2 SQL never ran | Row-limited `FOR UPDATE SKIP LOCKED` has engine quirks (Oracle may return fewer rows than the limit because it skips locked rows after limiting). The allocator must not assume it always gets `n` rows |
| `COUNTER` is correct but serialises on one row | Databases without skip-locked get no flash-sale path |
| Vendor baselines can drift from PostgreSQL V1 to V7 | No test compares entities with the vendor schema |
| MySQL Connector/J is GPL with FOSS exception; Oracle and DB2 drivers are not freely redistributable | Affects who can legally ship the jar |

### R3-C1 Executable capability probe (M, P0)

**Read first:** `db/DbCapabilityProbe.java`, `db/DbCapabilities.java`, `db/dialect/*QueryDialect.java`, `repository/ReservationUnitLockDao.java`, `config/ReservationProperties.java`, `db/DbCapabilityInitializer.java`.

**Do:**
1. After the metadata sniff, run the dialect's real skip-locked statement once inside a transaction that is rolled back, with a predicate that matches no row (for example `sku = '__capability_probe__'`) so no lock is taken. Use the same `ReservationUnitLockDao` SQL path as production, not a copy.
2. Result: `executed` (statement ran) or `failed` (any `SQLException`). If it fails, set `supportsSkipLocked=false`, maturity `BASIC`, effective strategy `COUNTER`, and log WARN with the SQL state and message. The metadata sniff only chooses *which dialect SQL to try*.
3. Property `inventory.reservation.probe` = `execute` (default) or `metadata` (escape hatch). Cache the result. Expose it (R3-C5).
4. If the operator forced `strategy=UNIT_POOL_SKIP_LOCKED` and the probe fails, fail startup with a clear message (already required by ADR 0021; add the test).

**Verify:** unit test with a mocked `DataSource` whose statement throws, expects `COUNTER`; integration test on H2 expects `COUNTER` and WARN; Testcontainers run on PostgreSQL, MySQL, MariaDB expects `UNIT_POOL_SKIP_LOCKED`.

### R3-C2 Make the allocator tolerate short results (M)

**Do:** `UnitPoolSkipLockedAllocator` must treat "fewer rows than requested" as a normal case: loop (max 3 tries, jittered 5 to 20 ms) and, if still short, refill once, then return "insufficient" without overselling. Add a unit test with a DAO stub returning fewer rows.
**Verify:** `FlashSaleHardeningConcurrencyTest` and `CrossDatabaseInvariantTest` still pass.

### R3-C3 Run Oracle, SQL Server and DB2 for real (M)

CI already has `test-supported-databases` (nightly). Make it honest:
1. Remove `continue-on-error` for SQL Server (it must pass or it is not "Supported").
2. Keep it for Oracle and DB2, but make the job write a result file `db-support-<engine>.json` (`{ "engine":..., "date":..., "passed": true|false }`) as an artifact.
3. README tier table cites the latest artifact, and an engine moves up a tier only after 4 consecutive green weeks (rule in old plan section 2.3).
4. If Oracle or DB2 SQL fails, fix the dialect SQL **in the dialect class** and keep the tier "Experimental" until green. Do not change the tier by editing docs.

### R3-C4 Schema parity test (S)

Add a test, run on every database in the matrix, that boots with `spring.jpa.hibernate.ddl-auto=validate` after Flyway. A mismatch between a vendor baseline and an entity fails CI. (Catches drift between `postgresql/V1..V7` and the vendor `V1` baselines.)

### R3-C5 Capabilities endpoint and admin footer (S)

`GET /api/admin/system/capabilities` (ADMIN): product, version, probe result, tier, effective strategy, flyway vendor folder, hot SKUs. Show it in the Admin area of the UI as a small card. This is the one place an operator can see "why am I on COUNTER".

### R3-C6 Decision gate: a fast path for databases without skip-locked (M, ADR only)

Old plan section 14 deferred `SHARDED_COUNTER`. The repository already has `stock_position_buckets` (ADR 0011, entity `StockPositionBucket`), which is the natural fit, so the cost is lower than when it was deferred.

**Do (no production code):** write **ADR 0027** comparing, for a database without skip-locked:
- `COUNTER` (today): simplest, one hot row.
- `SHARDED_COUNTER` over `stock_position_buckets`: K bucket rows per hot SKU, reserve from a random bucket, probe the others before answering "sold out", periodic rebalance. State the last-units edge case honestly.
- `UNIT_POOL_OPTIMISTIC`: random candidate ids and a conditional update with jittered retry.
Include a table of expected behaviour at 10, 100 and 1,000 concurrent buyers (**mark as estimates until measured**) and a spike plan: a throwaway benchmark on MariaDB 10.5 (no skip-locked) using the existing concurrency test harness.
**Stop and ask the human** to pick one. Do not implement before the answer.

### R3-C7 Driver packaging check (S)

Confirm what `inventory-service/build.gradle.kts` bundles. README must say, per engine: bundled or bring-your-own, and the licence. Oracle and DB2 are `compileOnly` after RM-7; verify that the Docker image documents how to add them (`docs/` page "Adding a JDBC driver").

---

## 5. Block D: finish the enterprise phases (priority order)

Use the cards in `ENTERPRISE_READINESS_PLAN.md` as the specification. Order, with the audit correction for each:

| Order | Card | Audit note |
|---|---|---|
| 1 | **T4.1** prod fail-fast | Seed passwords are still `admin123` etc. (`SecurityDataInitializer`). Currently only a WARN. Make `prod` refuse to start. |
| 2 | **R3-F = T4.2** cookie session + CSRF | Backend refresh cookie exists; UI and CSRF do not. Implement end to end; Playwright must assert `localStorage` holds no token. |
| 3 | **T3.1** reconcile pool vs master stock | Largest correctness gap. |
| 4 | **T3.2** import writes deltas | README "Known limitations" still describes the old behaviour. |
| 5 | **T3.3** actor and idempotency | No `created_by`, no `Idempotency-Key` anywhere. Migration in all five vendor folders. |
| 6 | **T4.3, T4.4** headers, parameterised SQL | `Content-Security-Policy` absent. `String.format` still builds pagination SQL in the dialects (values are validated ints, but convert to bind parameters or `Pageable`). |
| 7 | **T3.5, T3.4** soft delete, transfers | UI part is R3-B3. |
| 8 | **T7.1, T7.2** coverage gate, flash-sale load test | JaCoCo is configured in one file only; make it fail the build. |
| 9 | **T5.1 to T5.6** resilience, tracing, DLQ replay, runbooks | None started. |
| 10 | **T4.6, T7.3** supply chain, signed releases | No CodeQL, Trivy, SBOM or cosign yet. |
| 11 | **T6.x** API v1, webhooks, tenancy ADR | Last. |

Extra small cards found in the audit:

- **R3-D1 (S)** `UNVERIFIED` rows from R3-A1: add one test per row.
- **R3-D2 (S)** Replace the one-line "Dev Compose binds to all interfaces" gap: bind published ports to `127.0.0.1` in `infra/compose.dev.yml`, `docker-compose.dev.yml`, `podman-compose.dev.yml`.

---

## 6. Execution order

```
R3-A1 -> R3-A2 -> R3-A3 -> R3-A4
R3-B1 -> R3-B2
R3-C1 -> R3-C2 -> R3-C4 -> R3-C3 -> R3-C5 -> R3-C7 -> R3-C6 (ask human)
Block D in the table order (T4.1 first)
```

Blocks A and B can run in parallel with C if two agents use separate branches; rebase before merge and check migration numbers.

---

## 7. Definition of Done (every card)

- [ ] Acceptance met, with an automated test or a documented manual check.
- [ ] Verify output pasted into `PROGRESS.md` (evidence rule).
- [ ] Read-back done (rule 2).
- [ ] No test weakened, no applied migration edited, new migration present in all five vendor folders.
- [ ] README, ADR or runbook updated if behaviour changed, and `grep -rn "%%{init" README.md docs` is still empty.
- [ ] Commit titles are plain imperative sentences with no type prefix.

## 8. Exit criteria for the word "enterprise"

Restore the badge only when all are true:

1. README support table equals the latest CI results (R3-C3).
2. The capability probe executes SQL (R3-C1) and the reservation invariants pass on PostgreSQL, MySQL and MariaDB per PR, SQL Server nightly.
3. A role with permission can add, edit, adjust, import and delete stock from the UI, and a new user can find the button (R3-B1, R3-B2 green).
4. Sessions are HttpOnly cookies with CSRF; prod refuses default credentials (T4.1, R3-F).
5. Ledger, pool and master stock reconcile, with actor and idempotency on every mutation (T3.1 to T3.3).
6. Tracing, DLQ replay, SLO alerts, a flash-sale load test, and signed releases exist (Block D items 8 to 10).
