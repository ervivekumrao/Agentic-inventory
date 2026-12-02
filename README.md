<!--
  Copyright (c) 2026 Vivek Umrao.

  Licensed under the Apache License, Version 2.0 (the "License");
  you may not use this file except in compliance with the License.
  You may obtain a copy of the License at

      http://www.apache.org/licenses/LICENSE-2.0

  Unless required by applicable law or agreed to in writing, software
  distributed under the License is distributed on an "AS IS" BASIS,
  WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
  See the License for the specific language governing permissions and
  limitations under the License.
-->

<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo/logo-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/logo/logo-light.svg">
    <img alt="Smart Inventory" src="docs/assets/logo/logo-dark.svg" width="520">
  </picture>
</p>

<h3 align="center">Smart Inventory Management System</h3>

<p align="center">
  Flash-sale-safe stock reservations, a transactional event outbox, and an AI inventory assistant.<br>
  A polyglot microservices reference platform: Java and Spring Boot at the core, Python and FastAPI for AI and forecasting, React for the interface.
</p>

<p align="center">
  <a href="https://openjdk.org/"><img alt="Java 21" src="https://img.shields.io/badge/Java-21-orange.svg"></a>
  <a href="https://spring.io/projects/spring-boot"><img alt="Spring Boot 3.4.7" src="https://img.shields.io/badge/Spring%20Boot-3.4.7-6DB33F.svg"></a>
  <a href="https://fastapi.tiangolo.com/"><img alt="FastAPI, Python 3.11" src="https://img.shields.io/badge/FastAPI-Python%203.11-009688.svg"></a>
  <a href="https://react.dev/"><img alt="React 19" src="https://img.shields.io/badge/React-19-61DAFB.svg"></a>
  <a href="https://www.postgresql.org/"><img alt="PostgreSQL" src="https://img.shields.io/badge/PostgreSQL-supported-336791.svg"></a>
  <a href="https://gradle.org/"><img alt="Gradle 8.14" src="https://img.shields.io/badge/Gradle-8.14-02303A.svg"></a>
  <a href="infra/helm/smart-inventory"><img alt="Helm chart" src="https://img.shields.io/badge/Helm-chart-326CE5.svg"></a>
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-blue.svg"></a>
  <a href="#project-status"><img alt="Status: reference architecture and pilot" src="https://img.shields.io/badge/Status-reference%20architecture%20%2F%20pilot-yellow.svg"></a>
</p>

<p align="center">
  <a href="#quick-start">Quick start</a> &middot;
  <a href="#architecture">Architecture</a> &middot;
  <a href="#api-overview">API</a> &middot;
  <a href="#configuration">Configuration</a> &middot;
  <a href="#security">Security</a> &middot;
  <a href="#project-status">Status</a> &middot;
  <a href="#documentation">Docs</a>
</p>

> **Where it stands.** A solid reference architecture and a pilot-ready base for a single-warehouse, PostgreSQL deployment. It is not a drop-in replacement for an ERP or WMS. [Project status](#project-status) and [Known limitations](#known-limitations) list exactly what is finished, partial and planned, so you can judge fit quickly.

---

## Table of contents

- [Overview](#overview)
- [Features](#features)
- [Architecture](#architecture)
- [Technology stack](#technology-stack)
- [Quick start](#quick-start)
- [Using the system](#using-the-system)
- [API overview](#api-overview)
- [Configuration](#configuration)
- [Observability](#observability)
- [Security](#security)
- [Startup performance](#startup-performance)
- [Testing](#testing)
- [Deployment](#deployment)
- [Project structure](#project-structure)
- [Project status](#project-status)
- [Known limitations](#known-limitations)
- [Roadmap](#roadmap)
- [Documentation](#documentation)
- [Contributing](#contributing)
- [License](#license)

---

## Overview

| Problem | What this project provides |
| :--- | :--- |
| Overselling during traffic spikes, when two checkouts claim the last unit | Idempotent, non-blocking reservations (`FOR UPDATE SKIP LOCKED`) with time-to-live expiry and an atomic claim step |
| Slow, spreadsheet-driven replenishment | Low-stock detection, an approvable draft purchase order, and a supplier and purchase-order workflow |
| Cash tied up in slow-moving stock | A rule-based advisor that flags dead stock and suggests markdowns or transfers |
| Answers locked behind analysts | A chat assistant for stock, value and reorder questions, with Excel, Word and PDF export of answers |
| Running a distributed system blind | Correlation IDs, Prometheus metrics, SLO alert rules, a Grafana dashboard and runtime log-level control |


## Features

**Inventory core**
- Stock items with an append-only transaction ledger (adjustments, receipts, imports) and bulk or CSV import with row-level error reporting
- Reservations with an idempotency key, TTL expiry, a background reaper and an ownership check on claim and release
- Purchase orders and suppliers: create, approve and receive, with a draft generator driven by low-stock data
- Optimistic and pessimistic concurrency: `SKIP LOCKED` row picking, a Redis-backed admission-gate component (not yet connected, see [limitations](#known-limitations))

**Reliability**
- Transactional outbox: events are written in the same database transaction as the change, relayed to Kafka at least once, and dead-lettered after five failed attempts
- Cluster-safe scheduled jobs through ShedLock, so several replicas do not process the same rows
- Flyway-managed schema with validation on startup

**AI and analytics**
- Offline-capable intent classifier and templated answers, so the assistant works with no LLM key
- Optional LLM mode through a provider registry (OpenAI-compatible, Gemini, Anthropic); no model name is hard-coded and an unset model falls back to the offline path
- Demand forecasting (Holt linear trend with weekly factors, Croston for intermittent demand) and a backtest endpoint
- MCP tool adapter that exposes five tools to MCP-capable clients

**Platform**
- React and TypeScript web interface with inventory, purchase orders, reservation console, AI workspace and an admin log console
- Docker Compose, Podman and Helm packaging (HPA, PodDisruptionBudget, ingress, read-only root filesystem)
- Prometheus metrics, alert rules and a provisioned Grafana dashboard

## Architecture

```mermaid
flowchart TB
    subgraph CLIENTS["Clients"]
        UI["React web UI"]
        OPS["Operators and CI<br/>setup.sh, seed scripts"]
        MCPC["MCP clients<br/>Claude Desktop, Cursor"]
    end

    subgraph SERVICES["Services"]
        subgraph INV["inventory-service :8081"]
            SEC["Security: JWT, correlation ID, input guards"]
            CTRL["REST controllers"]
            CORE["Inventory, Reservation and<br/>Purchase-order services"]
            AIO["AiAgentService<br/>context building and fallback"]
            OUT["Outbox relay and Kafka producer"]
            WARM["Warm-up runner"]
        end
        CAT["catalog-service :8082<br/>HTTP Basic for writes"]
        subgraph FC["forecasting-service :8083"]
            CLS["Intent classifier<br/>and entity extraction"]
            LLM1["LLM provider registry"]
            FCT["/forecast, /forecast/backtest"]
            MCPA["MCP adapter, 5 tools"]
        end
    end

    subgraph DATA["Data and platform"]
        PG[("PostgreSQL")]
        MG[("MongoDB")]
        RD[("Redis")]
        KF[["Kafka and Zookeeper"]]
        PR["Prometheus and Grafana"]
    end

    EXT["External LLM<br/>optional"]

    UI -- "REST + JWT" --> SEC
    SEC --> CTRL --> CORE
    CTRL --> AIO
    CORE -- "JPA and JDBC" --> PG
    CORE -- "outbox rows" --> OUT
    OUT -- "events" --> KF
    AIO -- "GET /api/catalog (cached)" --> CAT
    CAT --> MG
    AIO -- "POST + X-API-KEY" --> FC
    FC -- "optional" --> EXT
    MCPC --> MCPA
    CORE -. "scheduled locks" .-> PG
    INV -- "/actuator/prometheus" --> PR
    CAT -- "/actuator/prometheus" --> PR
    OPS --> CTRL
    RD -. "admission gate: not wired" .-> CORE
```

### Reservation flow

```mermaid
sequenceDiagram
    autonumber
    participant C as Client
    participant I as inventory-service
    participant DB as PostgreSQL
    participant K as Kafka

    C->>I: POST /api/inventory/reservations/reserve (sku, quantity, reservationId)
    I->>DB: pick free units with FOR UPDATE SKIP LOCKED, mark RESERVED with expiry
    I-->>C: 201 Created (same reservationId returns the same result)
    Note over I,DB: reaper frees expired reservations every 15 seconds
    C->>I: POST /api/inventory/reservations/claim/{id}
    I->>DB: ownership check, deduct master stock atomically, mark units CLAIMED
    I->>DB: write outbox row in the same transaction
    I-->>C: 200 OK
    I-)K: outbox relay publishes the event (at least once)
```

## Technology stack

| Layer | Technology |
| :--- | :--- |
| Core services | Java 21, Spring Boot 3.4.7, Spring Security (JWT), Spring Data JPA, Flyway, ShedLock, virtual threads |
| AI and forecasting | Python 3.11, FastAPI, NumPy, pandas, scikit-learn, optional LLM providers |
| Web UI | React 19, TypeScript, Vite, Tailwind CSS, TanStack Query and Table, Recharts, Vitest |
| Data | PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, DB2, MongoDB, Redis, Kafka |
| Operations | Docker Compose, Podman, Helm, Prometheus, Grafana, Gradle 8.14 |

### Database support tiers

| Tier | Databases | Promise | CI |
| :--- | :--- | :--- | :--- |
| **Certified** | PostgreSQL 14+, MySQL 8.4+, MariaDB 10.6+ | Full support, including flash-sale load | Every pull request (Testcontainers) |
| **Supported** | SQL Server 2022 | Full support once nightly run is green | Nightly, must pass |
| **Experimental** | Oracle (Free 23), IBM DB2 LUW | Works after dialect SQL passes on container | Nightly, allowed to fail |
| **Basic mode** | Unsupported engines (MySQL 5.7, MariaDB <10.6, H2) | Correctness only (zero oversell) | Counter strategy forced in PR run |

### JDBC Driver Packaging & Licensing Matrix

| Database Engine | Artifact | License | Distribution Mode |
| :--- | :--- | :--- | :--- |
| **PostgreSQL** | `org.postgresql:postgresql` | BSD-2-Clause | Bundled in main distribution JAR |
| **MySQL** | `com.mysql:mysql-connector-j` | GPL v2 with FOSS Exception | Bundled in main distribution JAR |
| **MariaDB** | `org.mariadb.jdbc:mariadb-java-client` | LGPL v2.1 | Optional / Test runtime dependency |
| **SQL Server** | `com.microsoft.sqlserver:mssql-jdbc` | MIT License | Bundled in main distribution JAR |
| **Oracle** | `com.oracle.database.jdbc:ojdbc11` | Oracle Free Use Terms (OTN) | Bundled (Optional for restricted commercial deployments) |
| **IBM DB2** | `com.ibm.db2:jcc` | IBM License Agreement | Bundled (Optional for restricted commercial deployments) |

| Service | Port | Role |
| :--- | :---: | :--- |
| inventory-service | 8081 | Stock, reservations, purchase orders, auth, AI orchestration, serves the built web UI |
| catalog-service | 8082 | Product catalog and pricing (MongoDB) |
| forecasting-service | 8083 | Intent classification, answers, forecasting, MCP adapter |
| web-ui (dev server) | 5173 | Vite dev server with `/api` proxied to 8081 |
| Grafana, Prometheus | 3000, 9090 | Dashboards and metrics |
| PostgreSQL, PgBouncer | 5432, 6432 | Database and connection pooler (inventory-service connects to PostgreSQL directly) |
| MongoDB, Redis | 27017, 6379 | Catalog store and cache |
| Kafka, Zookeeper | 9092, 2181 | Event streaming |

## Quick start

**Prerequisites:** Docker or Podman with Compose, Python 3, and Git. On Windows, run everything inside WSL, not in PowerShell or CMD. A JDK is only needed if you build outside containers (Java 21).

```bash
git clone <repository-url>
cd Agentic-inventory

# Generates .env with random secrets, builds the images, starts the stack and seeds sample data
./scripts/setup.sh fresh postgres
```

Then open:

| What | URL |
| :--- | :--- |
| Web UI | http://localhost:8081/ |
| Inventory API docs (Swagger) | http://localhost:8081/swagger-ui.html |
| Catalog API docs | http://localhost:8082/swagger-ui.html |
| Forecasting API docs | http://localhost:8083/docs |
| Grafana | http://localhost:3000 |
| Prometheus | http://localhost:9090 |

### Day-to-day commands

```bash
./scripts/setup.sh up postgres          # start an existing environment
./scripts/setup.sh reload all           # rebuild services without touching databases
./scripts/setup.sh seed                 # re-seed sample data
./scripts/setup.sh destroy              # stop and remove containers, keep volumes
./scripts/setup.sh clean                # remove containers, volumes, networks and images (deletes data)
```

> `fresh` also accepts `mysql`, `mssql`, `oracle` and `db2` profiles, but only PostgreSQL is supported end to end. See [Known limitations](#known-limitations).

### Accounts and secrets

`setup.sh` writes a git-ignored `.env` containing generated values for `APP_JWT_SECRET` and `FORECASTING_API_KEY`. inventory-service refuses to start without a JWT secret of at least 32 bytes, and Compose refuses to start without both values. Never commit `.env`; [`.env.example`](.env.example) is the template.

| User | Role | Default password (development only) |
| :--- | :--- | :--- |
| `admin` | `ROLE_ADMIN` | `admin123` |
| `manager` | `ROLE_MANAGER` | `manager123` |
| `operator` | `ROLE_ENTRY_OPERATOR` | `operator123` |
| `viewer` | `ROLE_USER` | `viewer123` |

These passwords are public. Set `APP_SECURITY_DEFAULT_ADMIN_PASSWORD`, `..._MANAGER_...`, `..._OPERATOR_...` and `..._VIEWER_PASSWORD` before exposing the system to anyone else. catalog-service has its own HTTP Basic users (`admin`, `manager`) configured through `APP_SECURITY_ADMIN_PASSWORD` and `APP_SECURITY_MANAGER_PASSWORD`.

### Local development without containers for the app

```bash
# 1. Infrastructure only (PostgreSQL, Redis, Kafka, MongoDB, ...)
./scripts/setup.sh up postgres

# 2. inventory-service (needs the generated secret in the environment)
export APP_JWT_SECRET=$(grep ^APP_JWT_SECRET .env | cut -d= -f2)
./gradlew :inventory-service:bootRun

# 3. Web UI with hot reload, proxied to 8081
cd web-ui && npm ci && npm run dev          # http://localhost:5173

# 4. Forecasting service
cd forecasting-service && pip install -r requirements.txt
uvicorn app.main:app --port 8083 --reload
```

## Using the system

### Web interface

After signing in, the interface offers a dashboard with stock KPIs, a stock operations table, purchase orders, a reservation console, an AI workspace (chat with Excel, Word and PDF export), and, for administrators, a runtime log-level console that spans all three services. Source is in [`web-ui/`](web-ui); the production build is written to `inventory-service/src/main/resources/static/` and served by inventory-service. Rebuild and commit it together with any UI change:

```bash
cd web-ui && npm ci && npm run build
```

### API quick tour

```bash
# 1. Sign in and keep the token
TOKEN=$(curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])')

# 2. List stock (paged: ?page=0&size=50) and read the portfolio summary
curl -s -H "Authorization: Bearer $TOKEN" 'http://localhost:8081/api/inventory?page=0&size=10'
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/inventory/summary

# 3. Reserve two units, then claim the reservation
curl -s -X POST http://localhost:8081/api/inventory/reservations/reserve \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sku":"LAPTOP-PRO-15","quantity":2,"reservationId":"demo-0001","ttlSeconds":300}'
curl -s -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8081/api/inventory/reservations/claim/demo-0001

# 4. Ask the assistant (works offline; uses an LLM only if one is configured)
curl -s -X POST http://localhost:8081/api/ai/query \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"query":"Which items are low in stock?"}'
```

## API overview

Full, current documentation is served as OpenAPI at the Swagger URLs above. Summary:

<details>
<summary><strong>inventory-service</strong> (<code>:8081</code>, JWT bearer, role-based)</summary>

| Area | Endpoints |
| :--- | :--- |
| Authentication | `POST /api/auth/login`, `GET /api/auth/me` |
| Inventory | `GET /api/inventory` (paged), `GET /api/inventory/summary`, `GET /api/inventory/{sku}`, `POST /api/inventory`, `POST /api/inventory/bulk`, `DELETE /api/inventory/{sku}`, `POST /api/inventory/{sku}/adjust`, `GET /api/inventory/{sku}/transactions`, `GET /api/inventory/{sku}/locations` |
| Import | `POST /api/inventory/import/csv` (text body), `POST /api/inventory/import/file` (multipart) |
| Reservations | `POST /api/inventory/reservations/reserve`, `.../claim/{id}`, `.../release/{id}`, `GET .../active`, `GET .../pool/{sku}`, `POST .../simulate-flash-sale` |
| Purchase orders | `GET/POST /api/inventory/po`, `GET /api/inventory/po/{orderNumber}`, `POST .../approve`, `POST .../receive`, `GET/POST /api/inventory/suppliers` |
| AI | `POST /api/ai/query` (aliases `/api/ai/agent/chat`, `/api/ai/inventory-assistant`), `POST /api/ai/feedback` |
| Administration | `/api/admin/users`, `/api/admin/roles`, `/api/admin/config`, `/api/admin/multi-loggers` |

</details>

<details>
<summary><strong>catalog-service</strong> (<code>:8082</code>)</summary>

`GET /api/catalog`, `GET /api/catalog/{id}`, `GET /api/catalog/sku/{sku}` are public. `POST`, `PUT`, `DELETE` and `POST /bulk` require HTTP Basic with an admin or manager account.

</details>

<details>
<summary><strong>forecasting-service</strong> (<code>:8083</code>, <code>X-API-KEY</code> header)</summary>

`POST /forecast`, `POST /forecast/backtest`, `POST /api/ai/inventory-assistant` (alias `/api/ai/agent/chat`), `POST /api/ai/feedback`, `POST /mcp/tools/execute`, `GET /mcp/info`, `POST /admin/llm`, `GET/POST /api/admin/loggers`. `GET /health` is open for probes.

</details>

## Configuration

Settings come from environment variables. [`.env.example`](.env.example) lists all of them; the most important are:

| Variable | Purpose | Notes |
| :--- | :--- | :--- |
| `APP_JWT_SECRET` | Signs JWTs | Required, 32 bytes or more. Generate with `openssl rand -base64 48` |
| `FORECASTING_API_KEY` | Shared secret between inventory and forecasting services | Required in Compose and Helm |
| `ALLOW_INSECURE_DEV` | Lets forecasting-service run without a key | Keep `false` |
| `APP_SECURITY_DEFAULT_*_PASSWORD` | Passwords of the seeded users | Defaults are public |
| `ALLOWED_ORIGINS` | CORS origin allow-list for browsers | Comma-separated |
| `SPRING_DATASOURCE_*`, `DB_*` | Database connection | PostgreSQL |
| `LLM_PROVIDER`, `LLM_MODEL`, `OPENAI_API_KEY`, `GEMINI_API_KEY` | Optional LLM mode | `LLM_PROVIDER=none` keeps everything offline |
| `APPCDS_MODE`, `APP_WARMUP_*` | Startup optimisation switches | See [Startup performance](#startup-performance) |
| `VITE_DEMO_MODE` | Shows demo sign-in shortcuts in a UI build | Never enable for real use |

The JWT lifetime is the `app.jwt.expiration-ms` property (24 hours by default).

## Observability

- **Metrics:** each Java service exposes `/actuator/prometheus`; Prometheus scrapes them and loads the alert rules in [`infra/prometheus/alerts.yml`](infra/prometheus/alerts.yml). HTTP latency histograms are enabled, so P50, P95 and P99 panels work.
- **Dashboard:** Grafana provisions the data source and the dashboard `Smart Inventory - Operations` (traffic, errors, latency, database pool, JVM, reservations, outbox).
- **Tracing aids:** every request carries a correlation ID through logs and downstream calls. Distributed tracing is not yet implemented.
- **Log levels at runtime:** the admin log console changes levels across inventory, catalog and forecasting services without a restart.

Fill the dashboards with traffic from the running stack:

```bash
python scripts/generate_grafana_load.py
```

The generator signs in with the four development passwords above, so it works only while those are unchanged.

## Security

| Area | Current behavior |
| :--- | :--- |
| Authentication | inventory-service: JWT bearer tokens. catalog-service: HTTP Basic with two in-memory users. forecasting-service: `X-API-KEY` header |
| Authorization | Roles `ADMIN`, `MANAGER`, `ENTRY_OPERATOR`, `USER`; URL rules plus method-level checks; reservation claim and release verify ownership |
| Secrets | No built-in signing key. Services refuse to start without one. `.env` is git-ignored; secrets are generated by `setup.sh` |
| Passwords | BCrypt; minimum length enforced on user creation; the last enabled admin cannot be demoted or disabled |
| Browser | Markdown in chat is sanitised with DOMPurify; CORS uses an explicit allow-list |
| Containers | Runtime image runs as a non-root user (UID 10001) with root-owned, read-only application files; Helm sets a read-only root filesystem |
| Input | Page size is clamped, bulk and CSV imports are size-limited, forecasting inputs have bounds |
| Logging | User query text is logged by length only at INFO level |

**Known security gaps** (tracked, see [Known limitations](#known-limitations)): in-memory login throttling is present (`LoginRateLimiterService` blocks IP:username after 5 failed attempts for 15 minutes), no Content-Security-Policy or HSTS headers, the JWT is stored in browser `localStorage`, published container ports bind to all interfaces in the development Compose file, and the seeded users have public default passwords unless you override them.

**Reporting a vulnerability:** please contact the maintainer privately rather than opening a public issue, and include reproduction steps.

## Startup performance

Two startup optimisations exist for inventory-service:

- **Warm-up runner:** before the node reports ready, it exercises reservation paths inside a transaction that is always rolled back, writes no outbox rows or events and skips business metrics. Switch: `APP_WARMUP_ENABLED`.
- **AppCDS image:** the Dockerfile trains a class-data-sharing archive at build time, bakes it read-only into the image and starts the JVM with it. Switch: `APPCDS_MODE=baked|off`.

The benchmark harness ([`scripts/coldstart_bench.sh`](scripts/coldstart_bench.sh), [`scripts/coldstart_report.py`](scripts/coldstart_report.py)) measures time to ready, time to first reservation, early latency, classes loaded and memory. **Measured gains are not yet established:** the committed baseline predates the current image, and the AppCDS archive is built from the unextracted Spring Boot jar. Treat any figure in the docs as provisional until the harness output (CSV) is attached to a run. See [`docs/perf`](docs/perf) and [ADR 0012](docs/adr/0012-startup-optimization-appcds-and-warmup.md).

## Testing

```bash
./gradlew :inventory-service:test :catalog-service:test     # Java unit and integration tests
./gradlew build                                             # full build, including integration-tests
(cd forecasting-service && python -m pytest app -q)         # Python tests
(cd web-ui && npm ci && npm test && npm run build)         # UI tests and production build
python scripts/test_live_environment.py                     # end-to-end API checks against a running stack
```

Continuous integration (`.github/workflows/ci.yml`) builds and tests the Java, Python and web UI parts on every push. See [`docs/TESTING_AND_DEVOPS.md`](docs/TESTING_AND_DEVOPS.md).

## Deployment

| Target | How |
| :--- | :--- |
| Docker Compose | `./scripts/setup.sh fresh postgres` (development profile, see [Quick start](#quick-start)) |
| Podman | Same script; see [`docs/PODMAN_MIGRATION.md`](docs/PODMAN_MIGRATION.md) |
| Kubernetes | Helm chart in [`infra/helm/smart-inventory`](infra/helm/smart-inventory) with HPA, PodDisruptionBudget, ingress and a startup, readiness and liveness probe set. See [`docs/HELM_DEPLOYMENT.md`](docs/HELM_DEPLOYMENT.md) |

The chart requires `security.jwtSecret` and `security.forecastingApiKey` at install time (`helm install ... --set security.jwtSecret=$(openssl rand -base64 48)`), and has no defaults for them.

**Before production**, work through this checklist:

- [ ] Replace every secret and the default user passwords; run with `SPRING_PROFILES_ACTIVE=prod`
- [ ] Add authentication to MongoDB and Redis and do not publish their ports
- [ ] Add login throttling and security headers, then enforce the Content-Security-Policy
- [ ] Decide how reservation claims tie to payment, and test the reservation path under your own load
- [ ] Pin container image digests and review the Kafka and MongoDB versions for support status
- [ ] Decide your LLM data policy before setting an API key
- [ ] Move to OIDC or another single sign-on and an httpOnly cookie or refresh-token flow

## Project structure

```text
.
|-- inventory-service/      Java: stock, reservations, purchase orders, auth, AI orchestration
|-- catalog-service/        Java: product catalog (MongoDB)
|-- forecasting-service/    Python: intent agent, forecasting, MCP adapter, LLM providers, evals
|-- web-ui/                 React + TypeScript source (built output goes to inventory-service/static)
|-- integration-tests/      Cross-module integration tests
|-- infra/                  Compose files, Podman, Helm chart, Prometheus rules, Grafana provisioning
|-- scripts/                setup.sh, seed and load scripts, benchmark harness, AppCDS helpers
|-- config/                 Migration seeder configuration
|-- samples/                CSV import template
|-- docs/                   Architecture, ADRs, runbooks, performance notes, brand assets
|-- gradle/ gradlew         Gradle wrapper and version catalog
`-- .env.example            Environment template (copy to .env)
```

## Project status

Legend: **Implemented** (works as described), **Partial** (works with stated limits), **Planned** (designed or partly scaffolded, not working end to end).

| Capability | Status | Notes |
| :--- | :---: | :--- |
| Stock items, adjustments, append-only ledger | Implemented | Single warehouse per SKU |
| Reservations: reserve, claim, release, expiry, idempotency | Implemented | PostgreSQL only; 50 units per reservation, 500-unit pool per SKU |
| Purchase orders and suppliers | Implemented | Create, approve, receive; React workspace |
| Product catalog (MongoDB) | Implemented | `GET` endpoints are public by design |
| Authentication and roles | Partial | JWT in inventory-service (with in-memory rate limiting: 5 failed attempts locks IP:username for 15 min), HTTP Basic in catalog-service; no SSO |
| Transactional outbox and Kafka events | Implemented | At least once; dead-lettered after five attempts; the only consumer logs events |
| Cluster-safe scheduled jobs (ShedLock) | Implemented | Reaper, outbox relay and cleanup jobs |
| Redis flash-sale admission gate | Planned | Component and tests exist; nothing calls it yet |
| AI chat, offline intent classifier | Implemented | Works without any LLM |
| AI chat, LLM mode | Partial | OpenAI-compatible, Gemini and Anthropic adapters; answers are checked with numeric heuristics only; context is a sample of up to 250 SKUs plus a portfolio summary |
| Demand forecasting and backtest | Partial | Holt linear trend with weekly factors, Croston for intermittent demand; no seasonal model fitting |
| MCP adapter | Partial | Five tools; not yet used by the chat path |
| Feedback capture for active learning | Partial | Feedback is stored; similarity retrieval (ADR 0010) is not implemented |
| Multi-location stock positions (ADR 0011) | Planned | Schema and entities exist; UI and AI read single-location data |
| MySQL, Oracle, SQL Server, DB2 | Planned | Dialect classes exist; the reservation query and migrations are PostgreSQL-specific |
| Observability: metrics, alerts, dashboard, correlation IDs | Implemented | No distributed tracing |
| Packaging: Compose, Podman, Helm | Implemented | |
| Startup optimisation: warm-up and AppCDS image | Partial | Built and switchable; gains not yet independently measured |
| ERP, POS and e-commerce integrations, barcode scanning | Planned | CSV import only |

## Known limitations

- **PostgreSQL only.** The reservation query and the Flyway migrations are PostgreSQL-specific, whatever the dialect classes suggest.
- **Reservations and master stock can drift.** The reservation pool is filled from master stock when needed; a stock reduction by adjustment or import after the pool was filled can let a reservation succeed and its claim fail later. The claim step is not tied to a payment event.
- **CSV import overwrites quantities.** It does not update the reservation pool, and its ledger rows record the imported quantity rather than the difference from the previous quantity.
- **Event consumers.** Nothing consumes the Kafka events yet apart from a logging listener.
- **Forecasts are indicative.** There is no seasonal model fitting and the AI answer check is a numeric heuristic, so do not commit purchasing money on these numbers.
- **Security gaps.** In-memory login throttling exists (`LoginRateLimiterService` locks IP:username for 15 minutes after 5 failed attempts), no CSP or HSTS headers, token in `localStorage`, dev Compose ports bind to all interfaces, public default user passwords, and a known set of third-party dependency updates (the spreadsheet export library) is pending.
- **Web UI.** Desktop-first; the stock table shows at most the first 100 rows; the dashboard valuation is unavailable because prices live in the catalog and are not joined into stock data.
- **Third-party LLMs.** In LLM mode, inventory context is sent to the provider you configure. Decide your data policy first.

## Roadmap

| Phase | Focus |
| :--- | :--- |
| Hardening | Login throttling, security headers, loopback-bound dev ports, authenticated MongoDB and Redis, pinned image digests |
| Correctness | Reservation and master-stock reconciliation, ledger deltas for imports, a stock transaction type whitelist |
| Startup | Extracted-jar AppCDS build with a measured shared-class gate, reproducible benchmark CSVs |
| Data model | Multi-location stock positions and bucketed counters for hot SKUs (ADR 0011) |
| Integrations | Inbound ERP and POS webhooks with signature validation and idempotency |
| Intelligence | Similarity-based feedback retrieval (ADR 0010), seasonal forecasting, wiring the MCP tools into the chat path |

## Documentation

| Document | Contents |
| :--- | :--- |
| [Architecture](docs/ARCHITECTURE.md) | Components, data flow and design notes |
| [System containers](docs/SYSTEM_CONTAINER_ARCHITECTURE.md) | Container and network view |
| [AI agent architecture](docs/AI_AGENT_ARCHITECTURE.md) | Chat pipeline, intents, fallbacks |
| [AI agent investigation and training](docs/AI_AGENT_INVESTIGATION_AND_TRAINING.md) | Classifier data and evaluation |
| [Database and messaging](docs/DATABASE_AND_MESSAGING.md) | Schema, outbox and Kafka |
| [Testing and DevOps](docs/TESTING_AND_DEVOPS.md) | Test strategy and CI |
| [Helm deployment](docs/HELM_DEPLOYMENT.md) | Kubernetes install guide |
| [Podman migration](docs/PODMAN_MIGRATION.md) | Running without Docker |
| [Architecture decision records](docs/adr/README.md) | Index of ADR 0001 onward, with status |
| [Runbooks](docs/runbooks) and [performance notes](docs/perf) | Operations and startup measurements |
| [Brand guidelines](docs/BRAND_GUIDELINES.md) | Logos and palette |

## Contributing

Contributions are welcome. Please:

1. Open an issue first for anything larger than a small fix, and for anything that changes the API, the database schema, or authentication behavior.
2. Run everything in WSL on Windows (containers, Gradle, npm, Python), not in native PowerShell or CMD.
3. Keep one logical change per commit. Write commit titles as plain, imperative sentences with **no** type prefixes (`feat:`, `fix:` and similar), for example `Add owner filter to active reservations`.
4. Add or update tests with every behavior change, and run the commands in [Testing](#testing) before opening a pull request.
5. Never commit secrets, `.env` files or build output. Flyway migrations are immutable: add a new version instead of editing an old one.
6. If you change `web-ui/src`, rebuild and commit the bundle in `inventory-service/src/main/resources/static/`.
7. Update the documentation and the [status table](#project-status) in the same pull request. Do not describe unfinished work as done.

Significant design choices are recorded as ADRs in [`docs/adr`](docs/adr).

## License

Licensed under the [Apache License, Version 2.0](LICENSE). Copyright (c) 2026 Vivek Umrao.
