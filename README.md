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
  Flash-sale-safe stock reservations, a transactional event outbox, a role-based stock management UI and an AI inventory assistant.<br>
  A polyglot microservices reference platform: Java and Spring Boot at the core, Python and FastAPI for AI and forecasting, React for the interface.
</p>

<p align="center">
  <a href="https://openjdk.org/"><img alt="Java 21" src="https://img.shields.io/badge/Java-21-ED8B00?style=flat-square&logo=openjdk&logoColor=white"></a>
  <a href="https://spring.io/projects/spring-boot"><img alt="Spring Boot 3.4.7" src="https://img.shields.io/badge/Spring%20Boot-3.4.7-6DB33F?style=flat-square&logo=springboot&logoColor=white"></a>
  <a href="https://fastapi.tiangolo.com/"><img alt="FastAPI, Python 3.11" src="https://img.shields.io/badge/FastAPI-Python%203.11-009688?style=flat-square&logo=fastapi&logoColor=white"></a>
  <a href="https://react.dev/"><img alt="React 19" src="https://img.shields.io/badge/React-19-61DAFB?style=flat-square&logo=react&logoColor=black"></a>
  <a href="https://www.typescriptlang.org/"><img alt="TypeScript" src="https://img.shields.io/badge/TypeScript-Vite-3178C6?style=flat-square&logo=typescript&logoColor=white"></a>
  <a href="https://gradle.org/"><img alt="Gradle 8.14" src="https://img.shields.io/badge/Gradle-8.14-02303A?style=flat-square&logo=gradle&logoColor=white"></a>
  <a href="infra/helm/smart-inventory"><img alt="Helm chart" src="https://img.shields.io/badge/Helm-chart-0F1689?style=flat-square&logo=helm&logoColor=white"></a>
</p>

<p align="center">
  <a href="#database-support"><img alt="PostgreSQL verified" src="https://img.shields.io/badge/PostgreSQL-verified%20in%20CI-336791?style=flat-square&logo=postgresql&logoColor=white"></a>
  <a href="#database-support"><img alt="MySQL, MariaDB, SQL Server implemented" src="https://img.shields.io/badge/MySQL%20%C2%B7%20MariaDB%20%C2%B7%20SQL%20Server-implemented%2C%20CI%20pending-F59E0B?style=flat-square"></a>
  <a href="#database-support"><img alt="Oracle and DB2 experimental" src="https://img.shields.io/badge/Oracle%20%C2%B7%20DB2-experimental-9CA3AF?style=flat-square"></a>
  <a href="#project-status"><img alt="Status: reference architecture and pilot" src="https://img.shields.io/badge/Status-reference%20architecture%20%2F%20pilot-0284C7?style=flat-square"></a>
  <a href="LICENSE"><img alt="License: Apache 2.0" src="https://img.shields.io/badge/License-Apache%202.0-6366F1?style=flat-square"></a>
</p>

<p align="center">
  <a href="#quick-start"><strong>Quick start</strong></a> &middot;
  <a href="#architecture">Architecture</a> &middot;
  <a href="#database-support">Databases</a> &middot;
  <a href="#using-the-system">Web UI</a> &middot;
  <a href="#api-overview">API</a> &middot;
  <a href="#configuration">Configuration</a> &middot;
  <a href="#flash-sale-operations">Flash-sale ops</a> &middot;
  <a href="#security">Security</a> &middot;
  <a href="#project-status">Status</a> &middot;
  <a href="#documentation">Docs</a>
</p>

<p align="center">
  <img alt="Highlights: SKIP LOCKED reservations, transactional outbox, five SQL dialects, AI assistant" src="docs/assets/readme/highlights.svg" width="100%">
</p>

> **Where it stands.** A solid reference architecture and a pilot-ready base. PostgreSQL is the database verified end to end in CI; the other engines are implemented but their verification is still being completed (see [Database support](#database-support)). It is not a drop-in replacement for an ERP or WMS. [Project status](#project-status) and [Known limitations](#known-limitations) list exactly what is finished, partial and planned, so you can judge fit quickly.

---

## Table of contents

- [Overview](#overview)
- [Highlights of this release](#highlights-of-this-release)
- [Features](#features)
- [Architecture](#architecture)
- [Database support](#database-support)
- [Technology stack](#technology-stack)
- [Quick start](#quick-start)
- [Using the system](#using-the-system)
- [API overview](#api-overview)
- [Configuration](#configuration)
- [Flash-sale operations](#flash-sale-operations)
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
| Overselling during traffic spikes, when two checkouts claim the last unit | Idempotent, non-blocking reservations (one row per unit claimed with each database's skip-locked syntax), time-to-live expiry and an atomic claim step |
| Stock that can only be loaded by scripts | A role-based web UI to add items, adjust stock, import CSV files and raise purchase orders |
| Slow, spreadsheet-driven replenishment | Low-stock detection, an approvable draft purchase order, and a supplier and purchase-order workflow |
| Cash tied up in slow-moving stock | A rule-based advisor that flags dead stock and suggests markdowns or transfers |
| Answers locked behind analysts | A chat assistant for stock, value and reorder questions, with Excel, Word and PDF export of answers |
| Running a distributed system blind | Correlation IDs, Prometheus metrics, SLO alert rules, a Grafana dashboard and runtime log-level control |

## Highlights of this release

| Area | What changed | Where to look |
| :--- | :--- | :--- |
| **Portable reservations** | Strict `UNIT_POOL_SKIP_LOCKED` allocation with automatic SQL/Hibernate dialect selection (`AUTO`), an executable startup capability probe, fail-fast version checks, and dialect-specific parameterised lock SQL | [ADR 0021](docs/adr/0021-portable-reservation-strategies.md) · [ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md) |
| **Vendor-aware schema** | Flyway resolves a per-vendor migration folder (`V1`–`V12` on PostgreSQL; baselines `V1`, `V8`–`V12` on MySQL, SQL Server, Oracle, DB2) with `ddl-auto=validate` parity tests | `inventory-service/src/main/resources/db/migration/` |
| **Flash-sale hardening & reconciliation** | `READ COMMITTED` reservation transactions, single-refiller lock per SKU, `429` admission control (`Retry-After`), k6 2,000-VU flash-sale load test, and pool-vs-master reconciliation (`GET /api/v1/admin/reconciliation`) | [Flash-sale operations](#flash-sale-operations) |
| **Stock management UI** | Add item, edit/adjust/locations/transfers drawer with ledger history, delta-based CSV import wizard (`IMPORT_ADJUSTMENT`), suppliers and PO creation, server-side search/sort/paging, and catalog-backed dashboard valuation | [Web interface](#web-interface) |
| **Versioned API & webhooks** | `/api/v1/...` primary endpoints (with RFC 8594 `Deprecation`/`Sunset`/`Link` headers on `/api/...`), RFC 7807 `application/problem+json` errors, `Idempotency-Key` replay, multi-location transfers, and HMAC-SHA256 webhooks | [API overview](#api-overview) |
| **Security & observability** | `HttpOnly; SameSite=Lax` cookies + double-submit CSRF, `prod` fail-fast credential validator, Resilience4j circuit breakers, OpenTelemetry tracing, DLQ replay (`OUTBOX`), and 5 operational runbooks | [Security](#security) · [Observability](#observability) |
| **Build & supply-chain integrity** | UI build failures fail Gradle; JaCoCo / pytest / Vitest 70% coverage gates, Playwright E2E, Helm lint/assertions, Trivy/CodeQL/CycloneDX SBOM, and Cosign-signed releases | [Testing](#testing) |

Progress and audit status for all tasks are tracked in [`docs/plan/PROGRESS.md`](docs/plan/PROGRESS.md) and [`docs/plan/ENTERPRISE_READINESS_PLAN_R3.md`](docs/plan/ENTERPRISE_READINESS_PLAN_R3.md).

## Features

**Inventory core**
- Stock items with soft delete (`deleted_at`), restore-on-recreate, an append-only transaction ledger (`created_by` + `source`), delta-based CSV import (`IMPORT_ADJUSTMENT`) with row-level error reporting, and `Idempotency-Key` replay/conflict detection
- Item update (reorder threshold, location) separate from quantity changes, so every quantity change is recorded in the ledger
- Reservations with an idempotency key, TTL expiry, a background reaper, an ownership check on claim and release, and scheduled pool-vs-master reconciliation (`inventory.reconciliation.drift`)
- Purchase orders and suppliers: create, approve and receive, with a draft generator driven by low-stock data
- Multi-location stock positions (`GET /api/v1/inventory/{sku}/locations`), atomic inter-warehouse transfers (`POST /api/v1/inventory/transfers`), and signed inbound ERP/POS webhooks (`POST /api/v1/webhooks/{source}`)

**Reliability**
- Transactional outbox: events are written in the same database transaction as the change, relayed to Kafka at least once, dead-lettered after five failed attempts, deduplicated via `consumed_events`, and replayable via admin API/UI
- Resilience4j circuit breakers, bulkheads, and jittered GET retries around catalog and forecasting calls, with stale-cache and local fallbacks
- Cluster-safe scheduled jobs through ShedLock, so several replicas do not process the same rows
- Flyway-managed schema with validation on startup, resolved per database vendor, plus gRPC health checks (`grpc.health.v1.Health`) and shared `proto/` parity checks
- Admission control on the reserve path that sheds load with `429` instead of queueing on the connection pool

**AI and analytics**
- Offline-capable intent classifier and templated answers with multi-location stock aggregation and catalog-backed portfolio valuation (with stale-catalog indicator)
- Optional LLM mode through a provider registry (OpenAI-compatible, Gemini, Anthropic); no model name is hard-coded and an unset model falls back to the offline path
- Demand forecasting (Holt linear trend with weekly factors, Croston for intermittent demand) exposed over HTTP and gRPC (`x-internal-token` authenticated), plus a backtest endpoint
- MCP tool adapter that exposes five tools to MCP-capable clients

**Platform**
- React and TypeScript web interface: dashboard, stock operations, purchase orders, reservation console, AI workspace, user administration, runtime log console, DLQ replay, and database capabilities diagnostics
- Docker Compose (host ports bound to `127.0.0.1`), Podman and Helm packaging (HPA, PodDisruptionBudget, NetworkPolicy, ingress, gRPC ports & probes, read-only root filesystem)
- Prometheus metrics, expanded SLO alert rules, OpenTelemetry tracing (`traceparent` / OTLP), and a provisioned Grafana dashboard

## Architecture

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
        POOL["UNIT_POOL_SKIP_LOCKED<br/>strict skip-locked"]:::pool
        DBL["Auto QueryDialect +<br/>Flyway vendor folders"]:::db
        OUT["Outbox relay"]:::core
        AIO["AI orchestration"]:::ai
        EDGE --> CORE --> POOL --> DBL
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

    classDef client fill:#64748B24,stroke:#64748B,stroke-width:2px
    classDef edge fill:#F59E0B26,stroke:#D97706,stroke-width:2px
    classDef core fill:#0EA5E926,stroke:#0284C7,stroke-width:2px
    classDef pool fill:#10B98126,stroke:#059669,stroke-width:2px
    classDef db fill:#3B82F626,stroke:#2563EB,stroke-width:2px
    classDef ai fill:#8B5CF626,stroke:#7C3AED,stroke-width:2px
    classDef svc fill:#14B8A626,stroke:#0D9488,stroke-width:2px
    classDef data fill:#64748B1A,stroke:#64748B,stroke-width:2px
    style CLIENTS fill:#94A3B812,stroke:#64748B,stroke-width:1px
    style INV fill:#94A3B812,stroke:#64748B,stroke-width:1px
    style COMP fill:#94A3B812,stroke:#64748B,stroke-width:1px
    style DATA fill:#94A3B812,stroke:#64748B,stroke-width:1px
```

### Reservation flow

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
    C->>A: POST /api/v1/inventory/reservations/reserve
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

### How the reservation strategy is chosen

The application enforces strict `UNIT_POOL_SKIP_LOCKED` reservations across supported databases (with automatic SQL and Hibernate dialect selection). At startup, `DbCapabilityProbe` verifies the database engine, minimum version, and live skip-locked execution. Any outdated or unsupported database fails startup fast with an upgrade message instead of falling back to degraded single-row locking ([ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md)).

```mermaid
flowchart TB
    START(["Application start"]):::start --> PROBE["DbCapabilityProbe<br/>metadata + executable<br/>skip-locked query"]:::probe
    PROBE --> Q{"Supported version<br/>+ SKIP LOCKED OK?"}:::dec
    Q -->|"CERTIFIED / SUPPORTED"| UP["UNIT_POOL_SKIP_LOCKED<br/>auto SQL &amp; Hibernate<br/>dialect"]:::pool
    Q -->|"EXPERIMENTAL (Oracle 19c+ / DB2 11.5.4+)"| UPX["UNIT_POOL_SKIP_LOCKED<br/>warn: experimental"]:::exp
    Q -->|"TEST_ONLY (H2 2.2.220+)"| PROD{"prod profile<br/>active?"}:::dec
    Q -->|"Old / Unsupported / Probe failed"| FAIL["Fail startup fast<br/>upgrade DB required"]:::fail
    PROD -->|"yes"| FAIL
    PROD -->|"no (dev / test)"| UP
    UP --> HDR["Reservation header stores<br/>allocation_strategy"]:::hdr
    UPX --> HDR
    HDR --> REL["claim / release / expire"]:::hdr

    classDef start fill:#64748B24,stroke:#64748B,stroke-width:2px
    classDef probe fill:#0EA5E926,stroke:#0284C7,stroke-width:2px
    classDef dec fill:#6366F126,stroke:#4F46E5,stroke-width:2px
    classDef pool fill:#10B98126,stroke:#059669,stroke-width:2px
    classDef exp fill:#F59E0B26,stroke:#D97706,stroke-width:2px
    classDef fail fill:#F43F5E26,stroke:#E11D48,stroke-width:2px
    classDef hdr fill:#3B82F626,stroke:#2563EB,stroke-width:2px
```

| Strategy | Mechanism | Requirement |
| :--- | :--- | :--- |
| `UNIT_POOL_SKIP_LOCKED` (strictly required) | A bounded pool of unit rows per SKU, claimed with each engine's skip-locked syntax and refilled from the master ledger | Database must satisfy the minimum version and pass the executable `DbCapabilityProbe` skip-locked query |

### Reservation lifecycle

```mermaid
stateDiagram-v2
    direction LR
    [*] --> PENDING_PAYMENT: reserve (idempotent)
    PENDING_PAYMENT --> COMPLETED: claim after payment
    PENDING_PAYMENT --> FAILED: release
    PENDING_PAYMENT --> EXPIRED: TTL reaper 15 s
    COMPLETED --> [*]
    FAILED --> [*]
    EXPIRED --> [*]

    classDef active fill:#0EA5E926,stroke:#0284C7,stroke-width:2px
    classDef ok fill:#10B98126,stroke:#059669,stroke-width:2px
    classDef bad fill:#F43F5E26,stroke:#E11D48,stroke-width:2px
    classDef warn fill:#F59E0B26,stroke:#D97706,stroke-width:2px
    class PENDING_PAYMENT active
    class COMPLETED ok
    class FAILED bad
    class EXPIRED warn
```

## Database support

This platform **strictly requires skip-locked row claiming (`UNIT_POOL_SKIP_LOCKED`)** with no non-skip-locked fallback ([ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md)). SQL and Hibernate dialects are detected automatically (`INVENTORY_DB_TYPE=AUTO`) from JDBC metadata. If your database is below the minimum supported version, uses an unsupported table type, or fails the executable startup capability probe, startup fails fast and you must upgrade to a supported database version.

| Engine & Minimum Version | Target tier | Skip-locked syntax & conditions | Migrations | CI schedule ([`ci.yml`](.github/workflows/ci.yml)) |
| :--- | :---: | :--- | :--- | :--- |
| **PostgreSQL 12.0+** (14+ rec, 16 CI) | ![Certified](https://img.shields.io/badge/-Certified-2EA043?style=flat-square) | `FOR UPDATE SKIP LOCKED` (Hibernate 6.6 & Flyway minimum `12.0`; `< 12.0` fails fast) | `postgresql/` (`V1` to `V12`) | CI on every PR |
| **MySQL 8.0+** (8.4 LTS CI) | ![Certified](https://img.shields.io/badge/-Certified-2EA043?style=flat-square) | `FOR UPDATE SKIP LOCKED` (introduced in 8.0.1 & Hibernate 6.6 minimum; 5.7 fails fast) | `mysql/` (baseline `V1`, `V8` to `V12`) | CI on every PR |
| **MariaDB 10.6+** (11 CI) | ![Certified](https://img.shields.io/badge/-Certified-2EA043?style=flat-square) | `FOR UPDATE SKIP LOCKED` (added in 10.6; uses `MariaDBDialect` for Hibernate; `< 10.6` fails fast) | shares `mysql/` | CI on every PR |
| **SQL Server 2012 (11.0)+** (2016+ rec, 2022 CI) | ![Supported](https://img.shields.io/badge/-Supported-0284C7?style=flat-square) | `WITH (UPDLOCK, READPAST, ROWLOCK)` (`OFFSET/FETCH` & Hibernate 6.6 require `11.0+`; `< 11.0` fails fast) | `sqlserver/` (baseline `V1`, `V8` to `V12`) | Nightly (must pass; emits `db-support-sqlserver.json` artifact) |
| **Oracle 19c (19.0)+** (23 Free CI) | ![Experimental](https://img.shields.io/badge/-Experimental-9CA3AF?style=flat-square) | Subquery + `FOR UPDATE SKIP LOCKED` (Hibernate 6.6 & Flyway minimum `19c`; `< 19.0` fails fast) | `oracle/` (baseline `V1`, `V8` to `V12`) | Nightly, may fail (`continue-on-error`; emits `db-support-oracle.json` artifact) |
| **IBM DB2 LUW 11.5.4+** (11.5 Mod Pack 4+) | ![Experimental](https://img.shields.io/badge/-Experimental-9CA3AF?style=flat-square) | `WITH RS ... SKIP LOCKED DATA` (requires **11.5.4+ Mod Pack 4** and **row-organized tables**; BLU column-organized tables are rejected at probe time) | `db2/` (baseline `V1`, `V8` to `V12`) | Nightly, may fail (`continue-on-error`; emits `db-support-db2.json` artifact) |
| **H2 2.2.220+** (`2.3.232` bundled) | ![Test-only](https://img.shields.io/badge/-Test%20only-64748B?style=flat-square) | `FOR UPDATE SKIP LOCKED` in `MODE=PostgreSQL` (**blocked when `prod` profile is active**) | H2 uses PostgreSQL scripts | Unit & integration harness |

> Older or unsupported engines (including PostgreSQL `< 12`, MySQL `5.7`, MariaDB `< 10.6`, SQL Server `< 2012`, Oracle `< 19c`, Db2 `< 11.5.4` or column-organized Db2 tables) fail startup fast and require upgrading to a supported version. A database moves up a tier only after 4 consecutive green weeks of automated nightly runs (tracked via the `db-support-<engine>.json` workflow artifacts in [CI runs](../../actions/workflows/ci.yml)). See [`docs/plan/PROGRESS.md`](docs/plan/PROGRESS.md).

### JDBC drivers and licences

| Engine | Artifact | Licence | Packaging in `inventory-service` |
| :--- | :--- | :--- | :--- |
| PostgreSQL | `org.postgresql:postgresql` | BSD-2-Clause | Bundled (`implementation`) |
| MySQL | `com.mysql:mysql-connector-j` | GPL v2 with FOSS exception | Bundled (`implementation`); confirm the terms fit your distribution |
| MariaDB | `org.mariadb.jdbc:mariadb-java-client` | LGPL v2.1 | Testcontainers only; runtime uses `MYSQL` query dialect (`MariaDBDialect` auto-selected for Hibernate) |
| SQL Server | `com.microsoft.sqlserver:mssql-jdbc` | MIT | Bundled (`implementation`) |
| Oracle | `com.oracle.database.jdbc:ojdbc11` | Oracle Free Use Terms | Bring-your-own (`compileOnly`) — see [Adding a JDBC driver](docs/ADDING_JDBC_DRIVER.md) |
| IBM DB2 | `com.ibm.db2:jcc` | IBM licence agreement | Bring-your-own (`compileOnly`) — see [Adding a JDBC driver](docs/ADDING_JDBC_DRIVER.md) |

By default `INVENTORY_DB_TYPE` is `AUTO`, which detects the engine from `SPRING_DATASOURCE_URL` JDBC metadata (or can be pinned explicitly to `POSTGRESQL`, `MYSQL`, `MSSQL`, `ORACLE`, or `DB2`). For Oracle and DB2, see [Adding a JDBC driver](docs/ADDING_JDBC_DRIVER.md).

## Technology stack

| Layer | Technology |
| :--- | :--- |
| Core services | Java 21, Spring Boot 3.4.7, Spring Security (HttpOnly cookie/CSRF + Bearer JWT), Spring Data JPA, Flyway, ShedLock, Resilience4j, OpenTelemetry, virtual threads |
| AI and forecasting | Python 3.11, FastAPI, gRPC (`:9083`), NumPy, pandas, scikit-learn, optional LLM providers |
| Web UI | React 19, TypeScript, Vite, Tailwind CSS, TanStack Query and Table, Recharts, Vitest, Testing Library, Playwright |
| Data | PostgreSQL (verified); MySQL, MariaDB, SQL Server, Oracle, DB2 (see [Database support](#database-support)); MongoDB, Redis, Kafka |
| Operations | Docker Compose (`127.0.0.1`-bound dev ports), Podman, Helm, Prometheus, Grafana, OpenTelemetry Collector / Tempo (`otel` profile), Gradle 8.14, Testcontainers |

| Service | Port | Role |
| :--- | :---: | :--- |
| inventory-service | 8081 | Stock, reservations, purchase orders, auth, webhooks, AI orchestration, serves the built web UI |
| catalog-service | 8082 / 9082 | Product catalog and pricing (MongoDB); REST (`8082`) and internal gRPC (`9082`) |
| forecasting-service | 8083 / 9083 | Intent classification, answers, forecasting, MCP adapter; HTTP (`8083`) and internal gRPC (`9083`) |
| web-ui (dev server) | 5173 | Vite dev server with `/api` proxied to 8081 |
| Grafana, Prometheus | 3000, 9090 | Dashboards and metrics |
| PostgreSQL, PgBouncer | 5432, 6432 | Database and connection pooler (inventory-service connects to PostgreSQL directly) |
| MongoDB, Redis | 27017, 6379 | Catalog store and cache |
| Kafka, Zookeeper | 9092, 2181 | Event streaming |

## Quick start

**Prerequisites:** Docker or Podman with Compose, Python 3, and Git. On Windows, run everything inside WSL, not in PowerShell or CMD. Building outside containers needs Java 21 **and Node.js**, because the Gradle build also builds the web UI.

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
./scripts/setup.sh stop                 # gracefully stop all running containers (preserves state)
./scripts/setup.sh restart              # gracefully restart all running containers
./scripts/setup.sh reload all           # rebuild services without touching databases
./scripts/setup.sh seed                 # re-seed sample data
./scripts/setup.sh destroy              # stop and remove containers, keep volumes
./scripts/setup.sh clean                # remove containers, volumes, networks and images (deletes data)
```

> **Container Engine Selection:** Podman is the default rootless, daemonless engine. `setup.sh` detects `podman compose` / `podman-compose` automatically, with Docker as a fallback when Podman is not installed. Override with `CONTAINER_ENGINE=podman|docker`.
>
> `fresh` also accepts `mysql`, `mssql`, `oracle` and `db2` profiles. Only PostgreSQL is verified end to end today; see [Database support](#database-support).

### Accounts and secrets

`setup.sh` writes a git-ignored `.env` containing generated values for `APP_JWT_SECRET` and `FORECASTING_API_KEY`. inventory-service refuses to start without a JWT secret of at least 32 bytes, and Compose refuses to start without both values. Never commit `.env`; [`.env.example`](.env.example) is the template.

| User | Role | Default password (development only) |
| :--- | :--- | :--- |
| `admin` | `ROLE_ADMIN` | `admin123` |
| `manager` | `ROLE_MANAGER` | `manager123` |
| `operator` | `ROLE_ENTRY_OPERATOR` | `operator123` |
| `viewer` | `ROLE_USER` | `viewer123` |

These passwords are development defaults only. When `SPRING_PROFILES_ACTIVE=prod` is active, `ProdSecurityValidator` fails startup immediately if any default password, blank/short JWT secret, or wildcard `*` CORS origin is configured. Set `APP_SECURITY_DEFAULT_ADMIN_PASSWORD`, `..._MANAGER_...`, `..._OPERATOR_...` and `..._VIEWER_PASSWORD` before exposing the system. catalog-service has its own HTTP Basic users (`admin`, `manager`) configured through `APP_SECURITY_ADMIN_PASSWORD` and `APP_SECURITY_MANAGER_PASSWORD`.

### Local development without containers for the app

```bash
# 1. Infrastructure only (PostgreSQL, Redis, Kafka, MongoDB, ...)
./scripts/setup.sh up postgres

# 2. inventory-service (needs the generated secret in the environment; builds the web UI too)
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

After signing in, the navigation offers a **dashboard** with stock KPIs, **stock operations**, **purchase orders**, a **reservation console**, an **AI workspace** (chat with Excel, Word and PDF export) and, for administrators, **user administration** and a runtime **log-level console** that spans all three services. Clicking the **`SI`** project icon in the top navigation opens a closable **About Smart Inventory** popup displaying project version, build number, commit, JVM/Spring Boot runtime, and active database dialect/strategy details. Every action is shown only to roles the backend allows, and the backend enforces the same rules.

| Capability | Viewer<br>`USER` | Operator<br>`ENTRY_OPERATOR` | Manager<br>`MANAGER` | Admin<br>`ADMIN` |
| :--- | :---: | :---: | :---: | :---: |
| Browse stock with search, location and low-stock filters, sorting, paging; open item history | ✅ | ✅ | ✅ | ✅ |
| Add item; edit reorder threshold and location; adjust stock | – | ✅ | ✅ | ✅ |
| Create locations; import CSV files (wizard with preview and error log) | – | – | ✅ | ✅ |
| Delete an item (confirm by typing the SKU) | – | – | – | ✅ |
| View purchase orders and suppliers | ✅ | ✅ | ✅ | ✅ |
| Create and receive purchase orders | – | ✅ | ✅ | ✅ |
| Approve purchase orders; create suppliers | – | – | ✅ | ✅ |
| Reserve, claim and release in the reservation console | ✅ | ✅ | ✅ | ✅ |
| Run the flash-sale simulation | – | – | ✅ | ✅ |
| AI workspace | ✅ | ✅ | ✅ | ✅ |
| User administration, log console, `/actuator/**` | – | – | – | ✅ |

### Where do I add inventory?

Sign in as `operator` or `manager`; `viewer` is read-only. You can reach the Add Item workflow in three ways:

1. Click **`+ New item`** in the top navigation bar (available on every tab for permitted roles).
2. On the **Dashboard**, when total items is 0, click **Add your first item** or **Import CSV** in the empty-state card.
3. Open the **Stock Operations** tab and click **Add Item** or **Import CSV**.

For UI-only changes, rebuild the static bundle with:

```bash
cd web-ui && npm ci && npm run build
```

Source is in [`web-ui/`](web-ui). Gradle builds it into `inventory-service/src/main/resources/static/` as part of `processResources`; the generated bundle is git-ignored.

### API quick tour

```bash
# 1. Sign in (sets HttpOnly accessToken & refreshToken cookies; also returns accessToken for Bearer clients)
TOKEN=$(curl -s -X POST http://localhost:8081/api/v1/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])')

# 2. Search stock: paged, filtered, sorted (sort fields: sku, quantity, reorderThreshold, warehouseLocation, updatedAt)
curl -s -H "Authorization: Bearer $TOKEN" \
  'http://localhost:8081/api/v1/inventory?q=laptop&lowStock=true&sort=quantity,asc&page=0&size=10'
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/v1/inventory/summary

# 3. Add an item, change its settings, then adjust or transfer stock (every quantity change lands in the ledger)
curl -s -X POST http://localhost:8081/api/v1/inventory \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: demo-create-001' \
  -d '{"sku":"DEMO-001","quantity":25,"reorderThreshold":5,"warehouseLocation":"WH-A"}'
curl -s -X PUT http://localhost:8081/api/v1/inventory/DEMO-001 \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"reorderThreshold":8,"warehouseLocation":"WH-B"}'
curl -s -X POST http://localhost:8081/api/v1/inventory/DEMO-001/adjust \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"quantityChange":5,"transactionType":"ADJUSTMENT","referenceId":"PO-1001"}'

# 4. Reserve two units, then claim the reservation
curl -s -X POST http://localhost:8081/api/v1/inventory/reservations/reserve \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sku":"LAPTOP-PRO-15","quantity":2,"reservationId":"demo-0001","ttlSeconds":300}'
curl -s -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8081/api/v1/inventory/reservations/claim/demo-0001

# 5. Ask the assistant (works offline; uses an LLM only if one is configured)
curl -s -X POST http://localhost:8081/api/v1/ai/query \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"query":"Which items are low in stock?"}'
```

## API overview

Full, current documentation is served as OpenAPI at the Swagger URLs above (all 61 `/api/v1/...` operations). Legacy unversioned `/api/...` routes remain temporarily as aliases emitting RFC 8594 `Deprecation`, `Sunset`, and `Link` headers, and error responses conform to RFC 7807 `application/problem+json`. Summary:

<details open>
<summary><strong>inventory-service</strong> (<code>:8081</code>, <code>/api/v1</code>, HttpOnly cookie + CSRF or Bearer JWT, role-based)</summary>

| Area | Endpoints |
| :--- | :--- |
| Authentication | `POST /api/v1/auth/login`, `POST /api/v1/auth/refresh`, `POST /api/v1/auth/logout`, `GET /api/v1/auth/me` |
| Inventory | `GET /api/v1/inventory` (paged; `q`, `location`, `lowStock`, `sort`, `page`, `size`), `GET /api/v1/inventory/summary` (includes catalog valuation & `valuationStale`), `GET /api/v1/inventory/{sku}`, `POST /api/v1/inventory`, `PUT /api/v1/inventory/{sku}`, `POST /api/v1/inventory/bulk`, `DELETE /api/v1/inventory/{sku}` (soft delete), `POST /api/v1/inventory/{sku}/adjust`, `POST /api/v1/inventory/transfers`, `GET /api/v1/inventory/{sku}/transactions`, `GET /api/v1/inventory/{sku}/locations`, `GET /api/v1/inventory/database-info` |
| Locations | `GET /api/v1/inventory/locations`, `POST /api/v1/inventory/locations` |
| Import | `POST /api/v1/inventory/import/csv` (text body), `POST /api/v1/inventory/import/file` (multipart; writes `IMPORT_ADJUSTMENT` deltas) |
| Webhooks | `POST /api/v1/webhooks/{source}` (HMAC-SHA256 `X-Webhook-Signature`, 5-min `X-Webhook-Timestamp` replay window, persistent `X-Webhook-Event-Id` dedupe) |
| Reservations | `POST /api/v1/inventory/reservations/reserve`, `.../claim/{id}`, `.../release/{id}`, `GET .../active`, `GET .../pool/{sku}`, `POST .../simulate-flash-sale` |
| Purchase orders | `GET/POST /api/v1/inventory/po`, `GET /api/v1/inventory/po/{orderNumber}`, `POST .../approve`, `POST .../receive`, `GET/POST /api/v1/inventory/suppliers` |
| AI | `POST /api/v1/ai/query` (aliases `/api/v1/ai/agent/chat`, `/api/v1/ai/inventory-assistant`), `GET /api/v1/ai/copilot/dead-stock-advisor`, `GET /api/v1/ai/sales-history/{sku}`, `POST /api/v1/ai/copilot/purchase-order-draft`, `POST /api/v1/ai/feedback` |
| User & system | `GET/PUT /api/v1/user/profile`, `PUT /api/v1/user/profile/password`, `GET /api/v1/system/about` (authenticated About dialog payload) |
| Administration | `/api/v1/admin/users`, `/api/v1/admin/users/{id}` (`/roles`, `/status`), `/api/v1/admin/roles`, `/api/v1/admin/config`, `/api/v1/admin/multi-loggers`, `GET /api/v1/admin/reconciliation`, `GET/POST /api/v1/admin/outbox/dead-letters` (`/replay`, `/replay-all`), `GET /api/v1/admin/system/capabilities` |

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
| `INVENTORY_DB_TYPE` | Database dialect selection | `AUTO` (default; auto-detects from JDBC metadata) or explicit `POSTGRESQL`, `MYSQL`, `MSSQL`, `ORACLE`, `DB2` |
| `SPRING_DATASOURCE_*`, `DB_*` | Database connection | See [Database support](#database-support) |
| `LLM_PROVIDER`, `LLM_MODEL`, `OPENAI_API_KEY`, `GEMINI_API_KEY` | Optional LLM mode | `LLM_PROVIDER=none` keeps everything offline |
| `APPCDS_MODE`, `APP_WARMUP_*` | Startup optimisation switches | See [Startup performance](#startup-performance) |
| `VITE_DEMO_MODE` | Shows demo sign-in shortcuts in a UI build | Never enable for real use |

The JWT lifetime is the `app.jwt.expiration-ms` property (24 hours by default).

### Reservation settings

Spring relaxed binding applies, so `inventory.reservation.max-concurrent` can be set as `INVENTORY_RESERVATION_MAX_CONCURRENT`.

| Property | Default | Meaning |
| :--- | :---: | :--- |
| `inventory.reservation.strategy` | `AUTO` | `AUTO` or `UNIT_POOL_SKIP_LOCKED`. Strict `SKIP LOCKED` is required ([ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md)); unsupported DBs, outdated DB versions, or legacy `COUNTER` settings fail startup fast |
| `inventory.reservation.probe` | `execute` | `execute` runs a rolled-back skip-locked query at startup; `metadata` checks version thresholds only |
| `inventory.reservation.topup-enabled` | `false` | Turns on the scheduled job that tops up unit pools |
| `inventory.reservation.max-concurrent` | `20` | Maximum reservations in flight; extra requests receive `429` |
| `inventory.reservation.per-sku-max-concurrent` | `10` | Maximum reservations in flight per SKU |
| `inventory.reservation.hot-skus` | empty | SKUs designated for the larger pool |
| `inventory.reservation.pool-size`, `hot-pool-size` | `500`, `1000` | Declared pool sizes; the allocator currently uses a fixed 500 (see [Known limitations](#known-limitations)) |

## Flash-sale operations

- **Load shedding.** When too many reservations are in flight, the reserve call returns `429 Too Many Requests` with `Retry-After: 1` instead of waiting on the connection pool. Clients should retry with jitter. Counter: `inventory.reservation.rejected_congested`.
- **Isolation level.** Reserve, claim, release, expiry and refill run at `READ COMMITTED`, which avoids gap-lock deadlocks on MySQL and MariaDB.
- **Refill.** The pool of unit rows is refilled from the master ledger when it runs short, one refiller per SKU. The scheduled top-up (`topup-enabled`) is off by default; enable it only after reading the limitation on it below.
- **Strict skip-locked enforcement.** Fallback modes are disabled per [ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md); if the capability probe or database health degrades, readiness (`CapabilityReadinessHealthIndicator`) fails fast rather than silently downgrading locking behaviour.
- **Reaper.** Expired reservations are returned to the pool every 15 seconds under a ShedLock lock, so several replicas do not collide.
- **Sizing the pool.** A pool should cover peak reservations per second multiplied by the refill latency, with a safety factor of two to three.

## Observability

- **Metrics:** each Java service exposes `/actuator/prometheus` (protected in `inventory-service` by `ADMIN` role or constant-time `METRICS_SCRAPE_TOKEN`); Prometheus scrapes them and loads the SLO alert rules in [`infra/prometheus/alerts.yml`](infra/prometheus/alerts.yml). HTTP latency histograms are enabled, so P50, P95 and P99 panels work. Reservation and consistency metrics include `inventory.reservation.claims`, `inventory.reservation.rejected_congested`, `inventory.reconciliation.drift`, and `inventory.reconciliation.drift.units`.
- **Dashboard:** Grafana provisions the data source and the dashboard `Smart Inventory - Operations` (traffic, errors, latency, database pool, JVM, reservations, outbox).
- **Distributed tracing:** Micrometer Tracing with the OpenTelemetry OTLP exporter populates `[correlationId,traceId,spanId]` in `logback-spring.xml` (plus structured JSON logs under the `prod,json` profile) and propagates `X-Correlation-ID` and W3C `traceparent` into `forecasting-service`. Start the optional `otel` Compose profile to run the local OpenTelemetry Collector and Tempo backend.
- **Log levels & diagnostics at runtime:** the admin console changes log levels across all three services, inspects/replays dead-lettered outbox events, and displays database capabilities and pool reconciliation.
- **Startup report:** the application logs the detected database product and version, its capabilities and maturity, and the chosen reservation strategy.

Fill the dashboards with traffic from the running stack:

```bash
python scripts/generate_grafana_load.py
```

The generator signs in with the four development passwords above, so it works only while those are unchanged.

## Security

| Area | Current behavior |
| :--- | :--- |
| Authentication | `inventory-service`: `HttpOnly; SameSite=Lax` cookies (`accessToken` + rotating `refreshToken` on `/api/v1/auth/refresh`, `Secure` in `prod`/HTTPS) and stateless `Authorization: Bearer` tokens. `catalog-service`: HTTP Basic + `x-internal-token` gRPC auth. `forecasting-service`: `X-API-KEY` on HTTP + `x-internal-token` gRPC auth |
| Authorization | Roles `ADMIN`, `MANAGER`, `ENTRY_OPERATOR`, `USER`; URL rules plus method-level checks; the UI hides actions the role cannot perform, and the backend enforces them; reservation claim and release verify ownership |
| CSRF & browser storage | Double-submit CSRF (`CookieCsrfTokenRepository` / `X-XSRF-TOKEN`) is enforced on cookie-authenticated mutations; the React UI stores no JWTs in `localStorage`. CSP (`script-src 'self'`), HSTS, `Permissions-Policy`, `Referrer-Policy`, `X-Frame-Options`, `X-Content-Type-Options`, and DOMPurify Markdown sanitisation are enabled; CORS uses an explicit allow-list |
| Secrets & `prod` fail-fast | No built-in signing key; `ProdSecurityValidator` aborts startup in `prod` if default passwords, blank/short JWT secrets, or `*` CORS origins are set. `.env` is git-ignored and generated by `setup.sh` |
| Passwords | BCrypt; minimum length enforced on user creation and password change; the last enabled admin cannot be demoted or disabled |
| Login & webhook protection | In-memory throttling blocks an IP and username pair for 15 minutes after 5 failed attempts; `/api/v1/webhooks/{source}` validates HMAC-SHA256 signatures, a 5-minute timestamp window, and event-ID dedupe |
| Network & containers | Runtime images run as non-root (`UID 10001`); Helm sets `readOnlyRootFilesystem`, drops capabilities, and applies `NetworkPolicy`; `infra/docker-compose.dev.yml` binds all 17 published host ports to `127.0.0.1` |
| Input, audit & idempotency | Parameterised dialect SQL (`?` bind variables, zero `String.format` SQL assembly), allow-listed sort fields and `@Pattern` bean validation, `created_by`/`source` audit on `stock_transactions`, and 24h `Idempotency-Key` replay/422 conflict checks |
| Logging | User query text is logged by length only at INFO level |

**Security posture notes:** development profiles intentionally keep seeded convenience passwords (blocked in `prod`) and in-memory login throttling; OIDC/SSO integration is deferred to the enterprise roadmap.

**Reporting a vulnerability:** please contact the maintainer privately rather than opening a public issue, and include reproduction steps.

## Startup performance

Two startup optimisations exist for inventory-service:

- **Warm-up runner:** before the node reports ready, it exercises reservation paths inside a transaction that is always rolled back, writes no outbox rows or events and skips business metrics. Switch: `APP_WARMUP_ENABLED`.
- **AppCDS image:** the Dockerfile trains a class-data-sharing archive at build time, bakes it read-only into the image and starts the JVM with it. Switch: `APPCDS_MODE=baked|off`.

The benchmark harness ([`scripts/coldstart_bench.sh`](scripts/coldstart_bench.sh), [`scripts/coldstart_report.py`](scripts/coldstart_report.py)) measures time to ready, time to first reservation, early latency, classes loaded and memory. **Measured gains are not yet established:** the committed baseline predates the current image, and the AppCDS archive is built from the unextracted Spring Boot jar. Treat any figure in the docs as provisional until the harness output (CSV) is attached to a run. See [`docs/perf`](docs/perf) and [ADR 0012](docs/adr/0012-startup-optimization-appcds-and-warmup.md).

## Testing

```bash
./gradlew :inventory-service:test :catalog-service:test     # Java unit tests
./gradlew :integration-tests:test -PdbMatrix=postgresql     # integration suite on a Testcontainers database (needs Docker)
./gradlew build                                             # full build, including the web UI
(cd forecasting-service && python -m pytest app -q)         # Python tests
(cd web-ui && npm ci && npm test && npm run build)         # UI unit and component tests, production build
python scripts/test_live_environment.py                     # end-to-end API checks against a running stack
```

| Layer | What exists |
| :--- | :--- |
| Java unit & contract tests | Services, controllers (RBAC, RFC 7807 `ProblemDetail`, `/api/v1` + deprecation headers, OpenAPI v1 contract snapshot), dialect SQL strings, executable capability probe, allocators, reconciliation, gRPC health/auth, JaCoCo 70% line gate |
| Integration | Spring Boot context on real database containers; `SchemaParityIT` (`ddl-auto=validate` per vendor), `ReconciliationIT`, and the 5-invariant `CrossDatabaseInvariantTest` |
| Web UI | Vitest (`--coverage`, 70% line gate) and Testing Library for API client, permissions, empty state, ItemDrawer locations/transfers, DLQ replay, and dashboard valuation; Playwright E2E suite in `web-ui/e2e` wired into CI (`e2e-playwright`) |
| Python | `pytest --cov=app --cov-fail-under=70` covering forecasting kernel, intent classification, W3C `traceparent`, and `ForecastingServicer` gRPC integration + proto parity (`scripts/check_proto_parity.py`) |
| Supply chain & Helm | CI jobs for Trivy filesystem & image CRITICAL/HIGH gates, CycloneDX SBOM, CodeQL SAST (`java-kotlin`, `javascript-typescript`, `python`), `helm lint`/`helm template` manifest assertions, and nightly k6 flash-sale burst (`infra/load-tests/k6-flash-sale.js`) |

```mermaid
flowchart TB
    PUSH(["Push or pull request"]):::start --> B1["build-and-test<br/>Gradle, JaCoCo, pytest,<br/>Vitest, proto parity"]:::job
    B1 --> B2["test-certified-databases<br/>PostgreSQL, MySQL,<br/>MariaDB"]:::job
    B1 --> E2E["e2e-playwright<br/>Chromium E2E"]:::job
    PUSH --> SEC["supply-chain &amp; codeql<br/>Trivy, SBOM, CodeQL,<br/>helm-validate"]:::job
    CRON(["Nightly schedule"]):::start --> B3["test-supported-databases<br/>SQL Server, Oracle, DB2"]:::exp
    CRON --> K6["flash-sale-load-test<br/>k6 2,000-VU burst"]:::exp
    B2 --> OK(["Merge checks complete"]):::ok
    E2E --> OK
    SEC --> OK

    classDef start fill:#64748B24,stroke:#64748B,stroke-width:2px
    classDef job fill:#0EA5E926,stroke:#0284C7,stroke-width:2px
    classDef exp fill:#F59E0B26,stroke:#D97706,stroke-width:2px
    classDef ok fill:#10B98126,stroke:#059669,stroke-width:2px
```

See [`docs/TESTING_AND_DEVOPS.md`](docs/TESTING_AND_DEVOPS.md). `-PdbMatrix` selects the database family for the integration suite; progress and verification status are tracked in [`docs/plan/PROGRESS.md`](docs/plan/PROGRESS.md).

## Deployment

| Target | How |
| :--- | :--- |
| Docker Compose | `./scripts/setup.sh fresh postgres` (development profile, `127.0.0.1` bindings; see [Quick start](#quick-start)) |
| Podman | Same script; see [`docs/PODMAN_MIGRATION.md`](docs/PODMAN_MIGRATION.md) |
| Kubernetes | Helm chart in [`infra/helm/smart-inventory`](infra/helm/smart-inventory) with HPA, PodDisruptionBudget, NetworkPolicy, ingress, gRPC ports/probes, and startup/readiness/liveness probes. See [`docs/HELM_DEPLOYMENT.md`](docs/HELM_DEPLOYMENT.md) |

The chart requires `security.jwtSecret` and `security.forecastingApiKey` at install time (`helm install ... --set security.jwtSecret=$(openssl rand -base64 48)`), and has no defaults for them.

**Before production**, work through this checklist:

- [ ] Replace every secret (`APP_JWT_SECRET`, `FORECASTING_API_KEY`, `WEBHOOK_HMAC_SECRET`, `METRICS_SCRAPE_TOKEN`) and the default user passwords; run with `SPRING_PROFILES_ACTIVE=prod` (enforced by `ProdSecurityValidator`)
- [ ] Add authentication to MongoDB and Redis and do not publish their ports
- [ ] Choose a database from the [verified tier](#database-support) and run the reservation path under your own load (`infra/load-tests/k6-flash-sale.js`)
- [ ] Decide how reservation claims tie to payment
- [ ] Pin container image digests in `infra/docker-compose.dev.yml` / Helm and verify Cosign signatures on release artifacts
- [ ] Decide your LLM data policy before setting an API key
- [ ] Integrate OIDC or external SSO if centralized enterprise identity is required

## Project structure

```text
.
|-- inventory-service/      Java: stock, reservations, purchase orders, auth, AI orchestration
|   `-- src/main/resources/db/migration/   Flyway scripts per vendor: postgresql, mysql, sqlserver, oracle, db2
|-- catalog-service/        Java: product catalog (MongoDB)
|-- forecasting-service/    Python: intent agent, forecasting, MCP adapter, LLM providers, evals
|-- web-ui/                 React + TypeScript (src/api, src/hooks, src/components, e2e)
|-- integration-tests/      Cross-module integration tests and the Testcontainers database harness
|-- infra/                  Compose files, Podman, Helm chart, Prometheus rules, Grafana provisioning
|-- scripts/                setup.sh, seed and load scripts, benchmark harness, AppCDS helpers
|-- config/                 Migration seeder configuration
|-- samples/                CSV import template
|-- docs/                   Architecture, ADRs, runbooks, performance notes, plan and review, assets
|-- gradle/ gradlew         Gradle wrapper and version catalog
`-- .env.example            Environment template (copy to .env)
```

## Project status

Legend: ✅ **Implemented** (works as described) &middot; 🟡 **Partial** (works with stated limits) &middot; 🔵 **Planned** (designed or scaffolded, not working end to end).

| Capability | Status | Notes |
| :--- | :---: | :--- |
| Stock items, adjustments, append-only ledger | ✅ | Soft delete (`deleted_at`), `created_by`/`source` audit, 24h `Idempotency-Key`, pool-vs-master reconciliation |
| Reservations on PostgreSQL: reserve, claim, release, expiry, idempotency | ✅ | Unit pool with skip-locked; short-result retry + refill; 50 units per reservation |
| Reservations on other engines | 🟡 | Strict `UNIT_POOL_SKIP_LOCKED` with automatic SQL/Hibernate dialect selection & executable startup probe; see [Database support](#database-support) for minimum versions & CI matrix status |
| Non-skip-locked fallback (`COUNTER` mode) | ⚪ | **Retired per [ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md)** — unsupported or outdated DB versions fail startup fast and require upgrading |
| Admission control (`429`) | ✅ | Per-SKU semaphore isolation + optional `AdmissionGate` wired in `InventoryReservationController` |
| Stock management UI (add, edit, adjust, import, delete, transfers) | ✅ | Role-gated; server-side search, filters, sort and paging; `+ New item` & empty state; catalog valuation |
| Purchase orders and suppliers | ✅ | Create, approve, receive; React workspace |
| Multi-location stock positions & transfers | ✅ | Per-location table (`GET /api/v1/inventory/{sku}/locations`), atomic transfers (`POST /api/v1/inventory/transfers`), ItemDrawer `Locations` tab, AI multi-location sum |
| Product catalog (MongoDB) | ✅ | `GET` endpoints are public by design; internal gRPC with health check & `x-internal-token` |
| Authentication and roles | 🟡 | `HttpOnly; SameSite=Lax` cookie session + double-submit CSRF + rotating refresh token + `prod` fail-fast (`ProdSecurityValidator`); no OIDC/SSO yet |
| User profile and user administration | ✅ | Self-service profile and password change; admin user, role and status management |
| Transactional outbox, Kafka consumer dedupe & DLQ replay | ✅ | At least once; dead-lettered after five attempts; `consumed_events` deduplication; ADMIN DLQ replay API & UI |
| Cluster-safe scheduled jobs (ShedLock) | ✅ | Reaper, outbox relay, reconciliation, idempotency cleanup, and top-up jobs |
| Redis flash-sale admission gate | 🟡 | `FlashSaleAdmissionGate` hardened with TTL jitter behind `inventory.flash-sale.gate.enabled` |
| AI chat, offline intent classifier | ✅ | Works without any LLM; aggregates multi-location positions |
| AI chat, LLM mode | 🟡 | OpenAI-compatible, Gemini and Anthropic adapters; answers are checked with numeric heuristics only; context is a sample of up to 250 SKUs plus a portfolio summary |
| Demand forecasting and backtest | 🟡 | Shared Holt-Winters / Croston kernel exposed over HTTP & gRPC (`x-internal-token` + health service); no automatic seasonal period search |
| MCP adapter | 🟡 | Five tools; not yet used by the chat path |
| Feedback capture for active learning | ✅ | Stored via HTTP/gRPC with validation; similarity retrieval (ADR 0010) ready when `pgvector` embeddings are enabled |
| Observability: metrics, SLO alerts, OTel tracing, log/DLQ console | ✅ | Prometheus SLO alerts, Grafana dashboard, Micrometer OTel + `traceparent` propagation, `prod,json` logging |
| Packaging, supply chain & releases: Compose, Podman, Helm, Trivy/CodeQL/Cosign | ✅ | `127.0.0.1` dev bindings, Helm NetworkPolicy/gRPC checks, SBOM & keyless Cosign release workflow |
| Startup optimisation: warm-up and AppCDS image | 🟡 | Built and switchable; gains not yet independently measured |
| ERP, POS and e-commerce integrations | 🟡 | HMAC-SHA256 signed inbound webhooks (`POST /api/v1/webhooks/{source}`) and delta CSV import; outbound ERP connectors are custom |

## Known limitations

- **Oracle, DB2, and live container/CLI suites require CI or local Docker/CLI runs.** `DbCapabilityProbe` executes a rolled-back skip-locked query at startup (`R3-C1`), and nightly CI emits `db-support-<engine>.json` artifacts while keeping `continue-on-error` for Oracle/DB2 until 4 consecutive green weeks are recorded (`R3-C3`). External CLI checks (Vitest coverage, Playwright E2E, pytest, `promtool`, `helm lint`/`template`, and k6 burst) run in CI or locally with Docker/Node/Python/Helm installed.
- **The claim step is not tied to a payment event.** Reservation claim is triggered explicitly via API/UI rather than by an external payment gateway webhook.
- **Forecasts are indicative.** There is no automatic seasonal period fitting and the AI answer check is a numeric heuristic, so do not commit purchasing money on these numbers.
- **Identity & SSO.** Local username/password accounts (with `prod` fail-fast against defaults) and cookie/Bearer JWTs are implemented; OIDC/SAML enterprise SSO is not yet wired.
- **Build needs Node.** The Gradle build runs the web UI build (`npm ci && npm run build`), so full Gradle builds need Node unless `-PskipWebUi` is passed.
- **Web UI.** Desktop-first; dashboard valuation joins pricing from `catalog-service` and surfaces a `Cached / Catalog Offline` pill (`valuationStale`) when catalog calls degrade.
- **Third-party LLMs.** In LLM mode, inventory context is sent to the provider you configure. Decide your data policy first.

## Roadmap

```mermaid
flowchart TB
    D["DONE IN CODE (Phases 0-3)<br/>Portable reservations, CSRF,<br/>reconciliation, OTel, DLQ,<br/>API v1"]:::done --> V["CI &amp; SOAK VERIFICATION<br/>Testcontainers matrix,<br/>Playwright, k6 burst,<br/>Trivy/Cosign, Oracle/DB2"]:::now --> L["FUTURE ENTERPRISE<br/>OIDC/SSO, payment-event<br/>claim, multi-tenancy<br/>(ADR 0028)"]:::later

    classDef done fill:#10B98126,stroke:#059669,stroke-width:2px
    classDef now fill:#F59E0B26,stroke:#D97706,stroke-width:2px
    classDef later fill:#8B5CF626,stroke:#7C3AED,stroke-width:2px
```

| Phase | Focus |
| :--- | :--- |
| Block A & B: Truth & UI discoverability | Truth audit (`PROGRESS.md`), clean Mermaid diagrams, docs sync, repo hygiene, unmissable Add/Import UI (`+ New item` & Dashboard empty state), Playwright in CI |
| Block C: Database portability | Executable capability probe (`R3-C1`), short-result allocator tolerance (`R3-C2`), real Oracle/SQL Server/DB2 CI runs (`R3-C3`), schema parity tests (`R3-C4`), capabilities endpoint (`R3-C5`), ADR 0027 decision gate |
| Block D: Security & correctness | `prod` fail-fast (`T4.1`), HttpOnly cookie session + CSRF (`R3-F` / `T4.2`), pool/master reconciliation (`T3.1`), delta CSV import (`T3.2`), actor + idempotency (`T3.3`), security headers (`T4.3`), parameterised SQL (`T4.4`), soft delete & transfers (`T3.5`, `T3.4`) |
| Block D: Operability, API v1 & delivery | Coverage gates (`T7.1`), flash-sale k6 (`T7.2`), Resilience4j/OTel/DLQ replay/runbooks (`T5.1`–`T5.6`), Trivy/CodeQL/Cosign (`T4.6`, `T7.3`), `/api/v1` + RFC 7807 + HMAC webhooks + ADR 0028 + catalog valuation (`T6.x`), gRPC health/tests & Helm checks (`R3-D1`, `R3-D2`) |

The full sequence is in [`docs/plan/ENTERPRISE_READINESS_PLAN.md`](docs/plan/ENTERPRISE_READINESS_PLAN.md) and [`docs/plan/ENTERPRISE_READINESS_PLAN_R3.md`](docs/plan/ENTERPRISE_READINESS_PLAN_R3.md); progress and exact verification results are tracked in [`docs/plan/PROGRESS.md`](docs/plan/PROGRESS.md).

## Documentation

| Document | Contents |
| :--- | :--- |
| [Architecture](docs/ARCHITECTURE.md) | Components, data flow and design notes |
| [System containers](docs/SYSTEM_CONTAINER_ARCHITECTURE.md) | Container and network view |
| [AI agent architecture](docs/AI_AGENT_ARCHITECTURE.md) | Chat pipeline, intents, fallbacks |
| [AI agent investigation and training](docs/AI_AGENT_INVESTIGATION_AND_TRAINING.md) | Classifier data, `train_classifier.py`, and evaluation |
| [Database and messaging](docs/DATABASE_AND_MESSAGING.md) | Schema, outbox and Kafka |
| [Adding a JDBC driver](docs/ADDING_JDBC_DRIVER.md) | Bring-your-own Oracle and DB2 JDBC driver packaging |
| [Testing and DevOps](docs/TESTING_AND_DEVOPS.md) | Test strategy and CI |
| [Helm deployment](docs/HELM_DEPLOYMENT.md) | Kubernetes install guide |
| [Podman migration](docs/PODMAN_MIGRATION.md) | Running without Docker |
| [Architecture decision records](docs/adr/README.md) | Index of ADR 0001 onward ([ADR 0021](docs/adr/0021-portable-reservation-strategies.md) reservations, [ADR 0027](docs/adr/0027-non-skip-locked-fast-path-decision.md) strict `SKIP LOCKED` & DB matrix, [ADR 0028](docs/adr/0028-multi-tenancy-architecture-decision.md) multi-tenancy) |
| [Enterprise-readiness plan](docs/plan/ENTERPRISE_READINESS_PLAN.md), [Round 3 plan](docs/plan/ENTERPRISE_READINESS_PLAN_R3.md), [progress](docs/plan/PROGRESS.md) | The work plans and verified progress |
| [Runbooks](docs/runbooks) and [performance notes](docs/perf) | Operational runbooks (`backup-and-restore`, `flyway-vendor-migration`, `outbox-relay-scaling`, `jwt-secret-rotation`, `hikari-pool-sizing`, `cold-start-snapshots`) |
| [Brand guidelines](docs/BRAND_GUIDELINES.md) | Logos and palette |

## Contributing

Contributions are welcome. Please:

1. Open an issue first for anything larger than a small fix, and for anything that changes the API, the database schema, or authentication behavior.
2. Run everything in WSL on Windows (containers, Gradle, npm, Python), not in native PowerShell or CMD.
3. Keep one logical change per commit. Write commit titles as plain, imperative sentences with **no** type prefixes (`feat:`, `fix:` and similar), for example `Add owner filter to active reservations`.
4. Add or update tests with every behavior change, and run the commands in [Testing](#testing) before opening a pull request.
5. Never commit secrets, `.env` files or build output. Flyway migrations are immutable: add a new version instead of editing an old one, and add it to **every** vendor folder under `db/migration/` with the same version number.
6. The web UI bundle is generated by Gradle and git-ignored: change `web-ui/src` only, and do not commit files under `inventory-service/src/main/resources/static/assets/`.
7. Do not claim support for a database, strategy or feature that no automated test has executed. Update the documentation and the [status table](#project-status) in the same pull request, and do not describe unfinished work as done.

Significant design choices are recorded as ADRs in [`docs/adr`](docs/adr).

## License

Licensed under the [Apache License, Version 2.0](LICENSE). Copyright (c) 2026 Vivek Umrao.
