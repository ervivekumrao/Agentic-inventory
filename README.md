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
| **Portable reservations** | A `ReservationAllocator` port with two strategies (`UNIT_POOL_SKIP_LOCKED`, `COUNTER`), a startup capability probe, dialect-specific parameterised lock SQL for five SQL families, and the strategy recorded on every reservation | [ADR 0021](docs/adr/0021-portable-reservation-strategies.md) |
| **Vendor-aware schema** | Flyway resolves a per-vendor migration folder; the existing PostgreSQL history was moved unchanged | `inventory-service/src/main/resources/db/migration/` |
| **Flash-sale hardening** | `READ COMMITTED` reservation transactions, a single-refiller lock per SKU, grouped pool counts, an optional scheduled top-up, a strategy kill switch, and admission control that answers `429` with `Retry-After` | [Flash-sale operations](#flash-sale-operations) |
| **Stock management UI** | Add item, edit and adjust drawer with ledger history, CSV import wizard with preview, suppliers and purchase-order creation, server-side search, filters, sorting and paging | [Web interface](#web-interface) |
| **New API surface** | `PUT /api/inventory/{sku}`, search and filter parameters, a locations API, user profile endpoints | [API overview](#api-overview) |
| **Build integrity** | A UI build failure now fails the Gradle build; the UI bundle is generated, not committed | `inventory-service/build.gradle.kts` |

An independent review of this work and the fixes it requested are in [`docs/plan/REVIEW_AND_REMEDIATION.md`](docs/plan/REVIEW_AND_REMEDIATION.md).

## Features

**Inventory core**
- Stock items with an append-only transaction ledger (adjustments, receipts, imports) and bulk or CSV import with row-level error reporting
- Item update (reorder threshold, location) separate from quantity changes, so every quantity change is in the ledger
- Reservations with an idempotency key, TTL expiry, a background reaper and an ownership check on claim and release
- Purchase orders and suppliers: create, approve and receive, with a draft generator driven by low-stock data
- Locations API and multi-location stock-position tables (ADR 0011; the UI and AI still read single-location data)

**Reliability**
- Transactional outbox: events are written in the same database transaction as the change, relayed to Kafka at least once, and dead-lettered after five failed attempts
- Cluster-safe scheduled jobs through ShedLock, so several replicas do not process the same rows
- Flyway-managed schema with validation on startup, resolved per database vendor
- Admission control on the reserve path that sheds load with `429` instead of queueing on the connection pool

**AI and analytics**
- Offline-capable intent classifier and templated answers, so the assistant works with no LLM key
- Optional LLM mode through a provider registry (OpenAI-compatible, Gemini, Anthropic); no model name is hard-coded and an unset model falls back to the offline path
- Demand forecasting (Holt linear trend with weekly factors, Croston for intermittent demand) and a backtest endpoint
- MCP tool adapter that exposes five tools to MCP-capable clients

**Platform**
- React and TypeScript web interface: dashboard, stock operations, purchase orders, reservation console, AI workspace, user administration and a log console
- Docker Compose, Podman and Helm packaging (HPA, PodDisruptionBudget, ingress, read-only root filesystem)
- Prometheus metrics, alert rules and a provisioned Grafana dashboard

## Architecture

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
flowchart TB
    subgraph CLIENTS["Clients"]
        direction LR
        UI["React web UI<br/>role-based workflows"]:::client
        MCPC["MCP clients<br/>Claude Desktop, Cursor"]:::client
        OPS["Operators and CI<br/>setup.sh, seed scripts"]:::client
    end

    subgraph INV["inventory-service :8081  (Java 21, Spring Boot)"]
        direction TB
        EDGE["JWT auth, RBAC, CORS, correlation IDs<br/>reservation admission control (429 + Retry-After)"]:::edge
        CORE["REST controllers and services<br/>inventory, reservations, purchase orders"]:::core
        SEL{"AllocatorSelector<br/>capability probe + config"}:::select
        POOL["UNIT_POOL_SKIP_LOCKED<br/>default where supported"]:::pool
        CNT["COUNTER<br/>basic-mode fallback"]:::counter
        DBL["QueryDialect x5 + Flyway vendor folders"]:::db
        OUT["Outbox relay<br/>ShedLock singleton"]:::core
        AIO["AI orchestration<br/>context and fallback"]:::ai
        EDGE --> CORE --> SEL
        SEL --> POOL --> DBL
        SEL --> CNT --> DBL
        CORE --> OUT
        CORE --> AIO
    end

    subgraph COMP["Companion services"]
        direction TB
        CAT["catalog-service :8082<br/>product catalog"]:::svc
        FC["forecasting-service :8083<br/>FastAPI, forecasting, MCP"]:::ai
        MG[("MongoDB")]:::data
        CAT --> MG
    end

    subgraph DATA["Data and platform"]
        direction TB
        RDB[("Relational DB<br/>PostgreSQL, MySQL, MariaDB,<br/>SQL Server, Oracle, DB2")]:::data
        KF[["Kafka"]]:::data
        PR["Prometheus + Grafana"]:::data
        RD[("Redis<br/>gate not wired yet")]:::muted
    end

    CLIENTS ==>|"REST + JWT"| INV
    INV ==>|"JPA / JDBC, outbox events, metrics"| DATA
    INV -->|"cached GET, X-API-KEY"| COMP

    classDef client fill:#1E293B,stroke:#64748B,color:#E2E8F0
    classDef edge fill:#B45309,stroke:#F59E0B,color:#FFFBEB
    classDef core fill:#0284C7,stroke:#38BDF8,color:#F0F9FF
    classDef select fill:#6366F1,stroke:#A5B4FC,color:#fff
    classDef pool fill:#047857,stroke:#34D399,color:#ECFDF5
    classDef counter fill:#92400E,stroke:#FBBF24,color:#FFFBEB
    classDef db fill:#1D4ED8,stroke:#93C5FD,color:#EFF6FF
    classDef ai fill:#7C3AED,stroke:#C4B5FD,color:#F5F3FF
    classDef svc fill:#0F766E,stroke:#5EEAD4,color:#F0FDFA
    classDef data fill:#0F172A,stroke:#38BDF8,color:#E2E8F0
    classDef muted fill:#0F172A,stroke:#475569,color:#94A3B8,stroke-dasharray: 4 3
```

### Reservation flow

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
sequenceDiagram
    autonumber
    participant C as Client
    participant A as Admission control
    participant S as ReservationService
    participant L as Allocator<br/>(by strategy)
    participant DB as Relational DB
    participant K as Kafka

    rect rgba(56,189,248,0.14)
    Note over C,DB: Reserve (idempotent on reservationId)
    C->>A: POST /api/inventory/reservations/reserve
    A-->>C: 429 + Retry-After when congested
    A->>S: admitted
    S->>L: allocate(sku, qty) at READ COMMITTED
    L->>DB: lock units, SKIP LOCKED (dialect SQL)
    DB-->>L: locked rows (refill from ledger if short)
    L-->>S: reserved
    S->>DB: save header with allocation_strategy, TTL
    S-->>C: 201 Created
    end

    rect rgba(16,185,129,0.14)
    Note over C,K: Claim after payment (dispatch on stored strategy)
    C->>S: POST .../claim/{id}
    S->>L: claim(id) via header strategy
    S->>DB: ledger row, outbox row, master stock decrement
    S-->>C: 200 OK
    DB-)K: outbox relay publishes (at least once)
    end

    rect rgba(245,158,11,0.14)
    Note over S,DB: Reaper every 15 s frees expired reservations (ShedLock)
    end
```

### How the reservation strategy is chosen

The strategy is decided once at startup from what the database can do, can be forced to the basic fallback with a kill switch, and is **stored on each reservation**, so a strategy change never strands reservations created under the previous one.

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
flowchart TB
    START(["Application start"]):::start --> PROBE["DbCapabilityProbe<br/>product + version"]:::probe
    PROBE --> Q{"Skip-locked<br/>supported?"}:::dec
    Q -->|"PostgreSQL 9.5+, MySQL 8+,<br/>MariaDB 10.6+, SQL Server"| UP["UNIT_POOL_SKIP_LOCKED<br/>one row per unit, bounded pool"]:::pool
    Q -->|"Oracle, DB2<br/>(experimental)"| UPX["UNIT_POOL_SKIP_LOCKED<br/>warn: unverified"]:::exp
    Q -->|"MySQL 5.7, MariaDB below 10.6,<br/>H2, others"| CN["COUNTER<br/>atomic conditional UPDATE"]:::counter
    UP --> KS{"kill-switch<br/>on?"}:::dec
    UPX --> KS
    CN --> KS
    KS -->|"yes"| FORCE["force COUNTER"]:::counter
    KS -->|"no"| KEEP["keep selected strategy"]:::pool
    FORCE --> HDR["Reservation header stores<br/>allocation_strategy"]:::hdr
    KEEP --> HDR
    HDR --> REL["claim / release / expire<br/>dispatch on stored value"]:::hdr

    classDef start fill:#1E293B,stroke:#94A3B8,color:#F8FAFC
    classDef probe fill:#0284C7,stroke:#38BDF8,color:#F0F9FF
    classDef dec fill:#6366F1,stroke:#A5B4FC,color:#fff
    classDef pool fill:#047857,stroke:#34D399,color:#ECFDF5
    classDef exp fill:#92400E,stroke:#FBBF24,color:#FFFBEB
    classDef counter fill:#B45309,stroke:#FCD34D,color:#FFFBEB
    classDef hdr fill:#1D4ED8,stroke:#93C5FD,color:#EFF6FF
```

| Strategy | Mechanism | Best for |
| :--- | :--- | :--- |
| `UNIT_POOL_SKIP_LOCKED` (default where supported) | A bounded pool of unit rows per SKU, claimed with the database's skip-locked query, refilled from the master ledger | Flash-sale contention: concurrent checkouts lock different rows instead of queueing on one |
| `COUNTER` (basic mode) | One atomic conditional `UPDATE` on the stock row | Databases without skip-locked, and low-contention deployments |

### Reservation lifecycle

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
stateDiagram-v2
    direction LR
    [*] --> PENDING_PAYMENT: reserve (idempotent)
    PENDING_PAYMENT --> COMPLETED: claim after payment
    PENDING_PAYMENT --> FAILED: release
    PENDING_PAYMENT --> EXPIRED: TTL reaper, 15 s
    COMPLETED --> [*]
    FAILED --> [*]
    EXPIRED --> [*]
    classDef active fill:#0284C7,stroke:#38BDF8,color:#F0F9FF
    classDef ok fill:#047857,stroke:#34D399,color:#ECFDF5
    classDef bad fill:#BE123C,stroke:#FB7185,color:#FFF1F2
    classDef warn fill:#B45309,stroke:#FCD34D,color:#FFFBEB
    class PENDING_PAYMENT active
    class COMPLETED ok
    class FAILED bad
    class EXPIRED warn
```

## Database support

The reservation design needs a skip-locked row claim. PostgreSQL, MySQL 8, MariaDB 10.6+, SQL Server (`READPAST`), Oracle and DB2 all offer one with different syntax, so each dialect supplies its own parameterised SQL. Engines without it fall back to basic mode.

| Engine | Target tier | Reservation strategy | Migrations | Status today |
| :--- | :---: | :--- | :--- | :--- |
| **PostgreSQL 14+** | ![Certified](https://img.shields.io/badge/-Certified-2EA043?style=flat-square) | Unit pool, `FOR UPDATE SKIP LOCKED` | `postgresql/` (V1 to V8) | ✅ Integration suite runs on a Testcontainers PostgreSQL in CI |
| **MySQL 8.0+** | ![Certified target](https://img.shields.io/badge/-Certified%20target-2EA043?style=flat-square) | Unit pool, `FOR UPDATE SKIP LOCKED` | `mysql/` (baseline V1, V8) | 🟡 Implemented; multi-engine CI run pending |
| **MariaDB 10.6+** | ![Certified target](https://img.shields.io/badge/-Certified%20target-2EA043?style=flat-square) | Unit pool, `FOR UPDATE SKIP LOCKED` | shares `mysql/` | 🟠 Known gaps (migration folder mapping, driver); tracked in the review |
| **SQL Server 2022** | ![Supported target](https://img.shields.io/badge/-Supported%20target-0284C7?style=flat-square) | Unit pool, `UPDLOCK, READPAST` | `sqlserver/` | 🟠 Dialect selection fix and CI run pending |
| **Oracle 23 Free** | ![Experimental](https://img.shields.io/badge/-Experimental-9CA3AF?style=flat-square) | Unit pool, subquery plus `FOR UPDATE SKIP LOCKED` | `oracle/` | ⚪ Unverified; startup logs a warning |
| **IBM DB2 LUW** | ![Experimental](https://img.shields.io/badge/-Experimental-9CA3AF?style=flat-square) | Unit pool, `SKIP LOCKED DATA` | `db2/` | ⚪ Unverified; community-maintained |
| **MySQL 5.7, MariaDB below 10.6, H2** | ![Basic mode](https://img.shields.io/badge/-Basic%20mode-F59E0B?style=flat-square) | `COUNTER` | H2 uses the PostgreSQL scripts | ⚠️ Correctness only, no flash-sale throughput claim; H2 is for development and tests |

> A database is listed as verified only when an automated test has executed it. The review document explains each gap and the fix order.

### JDBC drivers and licences

| Engine | Artifact | Licence | Currently |
| :--- | :--- | :--- | :--- |
| PostgreSQL | `org.postgresql:postgresql` | BSD-2-Clause | Bundled |
| MySQL | `com.mysql:mysql-connector-j` | GPL v2 with FOSS exception | Bundled; confirm the terms fit your distribution |
| MariaDB | `org.mariadb.jdbc:mariadb-java-client` | LGPL v2.1 | Not yet bundled |
| SQL Server | `com.microsoft.sqlserver:mssql-jdbc` | MIT | Bundled |
| Oracle | `com.oracle.database.jdbc:ojdbc11` | Oracle Free Use Terms | Bundled; planned to become bring-your-own |
| IBM DB2 | `com.ibm.db2:jcc` | IBM licence agreement | Bundled; planned to become bring-your-own |

Select the engine with `INVENTORY_DB_TYPE` (`POSTGRESQL`, `MYSQL`, `MSSQL`, `ORACLE`, `DB2`) and point `SPRING_DATASOURCE_URL` at it. For MariaDB use `MYSQL`.

## Technology stack

| Layer | Technology |
| :--- | :--- |
| Core services | Java 21, Spring Boot 3.4.7, Spring Security (JWT), Spring Data JPA, Flyway, ShedLock, virtual threads |
| AI and forecasting | Python 3.11, FastAPI, NumPy, pandas, scikit-learn, optional LLM providers |
| Web UI | React 19, TypeScript, Vite, Tailwind CSS, TanStack Query and Table, Recharts, Vitest, Testing Library |
| Data | PostgreSQL (verified); MySQL, MariaDB, SQL Server, Oracle, DB2 (see [Database support](#database-support)); MongoDB, Redis, Kafka |
| Operations | Docker Compose, Podman, Helm, Prometheus, Grafana, Gradle 8.14, Testcontainers |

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

These passwords are public. Set `APP_SECURITY_DEFAULT_ADMIN_PASSWORD`, `..._MANAGER_...`, `..._OPERATOR_...` and `..._VIEWER_PASSWORD` before exposing the system to anyone else. catalog-service has its own HTTP Basic users (`admin`, `manager`) configured through `APP_SECURITY_ADMIN_PASSWORD` and `APP_SECURITY_MANAGER_PASSWORD`.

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

After signing in, the navigation offers a **dashboard** with stock KPIs, **stock operations**, **purchase orders**, a **reservation console**, an **AI workspace** (chat with Excel, Word and PDF export) and, for administrators, **user administration** and a runtime **log-level console** that spans all three services. Every action is shown only to roles the backend allows, and the backend enforces the same rules.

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

Source is in [`web-ui/`](web-ui). Gradle builds it into `inventory-service/src/main/resources/static/` as part of `processResources`; the generated bundle is git-ignored. To build it alone:

```bash
cd web-ui && npm ci && npm run build
```

### API quick tour

```bash
# 1. Sign in and keep the token
TOKEN=$(curl -s -X POST http://localhost:8081/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"admin123"}' | python3 -c 'import sys,json; print(json.load(sys.stdin)["accessToken"])')

# 2. Search stock: paged, filtered, sorted (sort fields: sku, quantity, reorderThreshold, warehouseLocation, updatedAt)
curl -s -H "Authorization: Bearer $TOKEN" \
  'http://localhost:8081/api/inventory?q=laptop&lowStock=true&sort=quantity,asc&page=0&size=10'
curl -s -H "Authorization: Bearer $TOKEN" http://localhost:8081/api/inventory/summary

# 3. Add an item, change its settings, then adjust its quantity (every quantity change lands in the ledger)
curl -s -X POST http://localhost:8081/api/inventory \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sku":"DEMO-001","quantity":25,"reorderThreshold":5,"warehouseLocation":"WH-A"}'
curl -s -X PUT http://localhost:8081/api/inventory/DEMO-001 \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"reorderThreshold":8,"warehouseLocation":"WH-B"}'
curl -s -X POST http://localhost:8081/api/inventory/DEMO-001/adjust \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"quantityChange":5,"transactionType":"ADJUSTMENT","referenceId":"PO-1001"}'

# 4. Reserve two units, then claim the reservation
curl -s -X POST http://localhost:8081/api/inventory/reservations/reserve \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"sku":"LAPTOP-PRO-15","quantity":2,"reservationId":"demo-0001","ttlSeconds":300}'
curl -s -X POST -H "Authorization: Bearer $TOKEN" \
  http://localhost:8081/api/inventory/reservations/claim/demo-0001

# 5. Ask the assistant (works offline; uses an LLM only if one is configured)
curl -s -X POST http://localhost:8081/api/ai/query \
  -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -d '{"query":"Which items are low in stock?"}'
```

## API overview

Full, current documentation is served as OpenAPI at the Swagger URLs above. Summary:

<details open>
<summary><strong>inventory-service</strong> (<code>:8081</code>, JWT bearer, role-based)</summary>

| Area | Endpoints |
| :--- | :--- |
| Authentication | `POST /api/auth/login`, `GET /api/auth/me` |
| Inventory | `GET /api/inventory` (paged; `q`, `location`, `lowStock`, `sort`, `page`, `size`), `GET /api/inventory/summary`, `GET /api/inventory/{sku}`, `POST /api/inventory`, `PUT /api/inventory/{sku}`, `POST /api/inventory/bulk`, `DELETE /api/inventory/{sku}`, `POST /api/inventory/{sku}/adjust`, `GET /api/inventory/{sku}/transactions`, `GET /api/inventory/{sku}/locations`, `GET /api/inventory/database-info` |
| Locations | `GET /api/inventory/locations`, `POST /api/inventory/locations` |
| Import | `POST /api/inventory/import/csv` (text body), `POST /api/inventory/import/file` (multipart) |
| Reservations | `POST /api/inventory/reservations/reserve`, `.../claim/{id}`, `.../release/{id}`, `GET .../active`, `GET .../pool/{sku}`, `POST .../simulate-flash-sale` |
| Purchase orders | `GET/POST /api/inventory/po`, `GET /api/inventory/po/{orderNumber}`, `POST .../approve`, `POST .../receive`, `GET/POST /api/inventory/suppliers` |
| AI | `POST /api/ai/query` (aliases `/api/ai/agent/chat`, `/api/ai/inventory-assistant`), `POST /api/ai/feedback` |
| User profile | `GET/PUT /api/user/profile`, `PUT /api/user/profile/password` |
| Administration | `/api/admin/users`, `/api/admin/users/{id}` (`/roles`, `/status`), `/api/admin/roles`, `/api/admin/config`, `/api/admin/multi-loggers` |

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
| `INVENTORY_DB_TYPE` | Database family | `POSTGRESQL` (default), `MYSQL`, `MSSQL`, `ORACLE`, `DB2` |
| `SPRING_DATASOURCE_*`, `DB_*` | Database connection | See [Database support](#database-support) |
| `LLM_PROVIDER`, `LLM_MODEL`, `OPENAI_API_KEY`, `GEMINI_API_KEY` | Optional LLM mode | `LLM_PROVIDER=none` keeps everything offline |
| `APPCDS_MODE`, `APP_WARMUP_*` | Startup optimisation switches | See [Startup performance](#startup-performance) |
| `VITE_DEMO_MODE` | Shows demo sign-in shortcuts in a UI build | Never enable for real use |

The JWT lifetime is the `app.jwt.expiration-ms` property (24 hours by default).

### Reservation settings

Spring relaxed binding applies, so `inventory.reservation.max-concurrent` can be set as `INVENTORY_RESERVATION_MAX_CONCURRENT`.

| Property | Default | Meaning |
| :--- | :---: | :--- |
| `inventory.reservation.strategy` | `AUTO` | `AUTO`, `UNIT_POOL_SKIP_LOCKED` or `COUNTER`. `AUTO` picks the unit pool when the capability probe says skip-locked works, otherwise `COUNTER`. An explicit strategy the database cannot support stops startup with a clear message |
| `inventory.reservation.kill-switch` | `false` | Forces new reservations onto `COUNTER`. Existing reservations still finish under the strategy stored on them |
| `inventory.reservation.topup-enabled` | `false` | Turns on the scheduled job that tops up unit pools |
| `inventory.reservation.max-concurrent` | `20` | Maximum reservations in flight; extra requests receive `429` |
| `inventory.reservation.per-sku-max-concurrent` | `10` | Maximum reservations in flight per SKU |
| `inventory.reservation.hot-skus` | empty | SKUs designated for the larger pool |
| `inventory.reservation.pool-size`, `hot-pool-size` | `500`, `1000` | Declared pool sizes; the allocator currently uses a fixed 500 (see [Known limitations](#known-limitations)) |

## Flash-sale operations

- **Load shedding.** When too many reservations are in flight, the reserve call returns `429 Too Many Requests` with `Retry-After: 1` instead of waiting on the connection pool. Clients should retry with jitter. Counter: `inventory.reservation.rejected_congested`.
- **Isolation level.** Reserve, claim, release, expiry and refill run at `READ COMMITTED`, which avoids gap-lock deadlocks on MySQL and MariaDB.
- **Refill.** The pool of unit rows is refilled from the master ledger when it runs short, one refiller per SKU. The scheduled top-up (`topup-enabled`) is off by default; enable it only after reading the limitation on it below.
- **Kill switch.** If the unit-pool path misbehaves in production, set `inventory.reservation.kill-switch=true` and restart: new reservations use `COUNTER`, and the strategy stored on each existing reservation still governs its claim and release.
- **Reaper.** Expired reservations are returned to the pool every 15 seconds under a ShedLock lock, so several replicas do not collide.
- **Sizing the pool.** A pool should cover peak reservations per second multiplied by the refill latency, with a safety factor of two to three.

## Observability

- **Metrics:** each Java service exposes `/actuator/prometheus`; Prometheus scrapes them and loads the alert rules in [`infra/prometheus/alerts.yml`](infra/prometheus/alerts.yml). HTTP latency histograms are enabled, so P50, P95 and P99 panels work. Reservation metrics include `inventory.reservation.claims` and `inventory.reservation.rejected_congested`.
- **Dashboard:** Grafana provisions the data source and the dashboard `Smart Inventory - Operations` (traffic, errors, latency, database pool, JVM, reservations, outbox).
- **Tracing aids:** every request carries a correlation ID through logs and downstream calls. Distributed tracing is not yet implemented.
- **Log levels at runtime:** the admin log console changes levels across inventory, catalog and forecasting services without a restart.
- **Startup report:** the application logs the detected database product and version, its capabilities and maturity, and the chosen reservation strategy.

Fill the dashboards with traffic from the running stack:

```bash
python scripts/generate_grafana_load.py
```

The generator signs in with the four development passwords above, so it works only while those are unchanged.

## Security

| Area | Current behavior |
| :--- | :--- |
| Authentication | inventory-service: JWT bearer tokens. catalog-service: HTTP Basic with two in-memory users. forecasting-service: `X-API-KEY` header |
| Authorization | Roles `ADMIN`, `MANAGER`, `ENTRY_OPERATOR`, `USER`; URL rules plus method-level checks; the UI hides actions the role cannot perform, and the backend enforces them; reservation claim and release verify ownership |
| Secrets | No built-in signing key. Services refuse to start without one. `.env` is git-ignored; secrets are generated by `setup.sh` |
| Passwords | BCrypt; minimum length enforced on user creation and password change; the last enabled admin cannot be demoted or disabled |
| Login protection | In-memory throttling blocks an IP and username pair for 15 minutes after 5 failed attempts |
| Browser | Markdown in chat is sanitised with DOMPurify; CORS uses an explicit allow-list |
| Containers | Runtime image runs as a non-root user (UID 10001) with root-owned, read-only application files; Helm sets a read-only root filesystem |
| Input | Page size is clamped, sort fields are allow-listed, bulk and CSV imports are size-limited, lock queries use bind parameters, forecasting inputs have bounds |
| Logging | User query text is logged by length only at INFO level |

**Known security gaps** (tracked in [Known limitations](#known-limitations)): no Content-Security-Policy or HSTS headers, the JWT is stored in browser `localStorage`, published container ports bind to all interfaces in the development Compose file, and the seeded users have public default passwords unless you override them.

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
| Java unit tests | Services, controllers (including role and conflict cases), dialect SQL strings, capability-probe mapping, allocators |
| Integration | Spring Boot context on a real database container; a concurrency invariant suite (no overselling, ledger parity, idempotent replay, outbox atomicity) |
| Web UI | Vitest and Testing Library for the API layer, permission hook and every management component; a Playwright smoke spec in `web-ui/e2e` (run locally; not yet wired into CI) |
| Python | pytest for forecasting, intent classification and evaluation |

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
flowchart TB
    PUSH(["Push or pull request"]):::start --> B1["build-and-test<br/>Gradle test + assemble, pytest,<br/>npm test + build, AppCDS script check"]:::job
    B1 --> B2["test-certified-databases<br/>integration suite on Testcontainers<br/>PostgreSQL today, multi-engine matrix in progress"]:::job
    CRON(["Nightly schedule"]):::start --> B3["test-supported-databases<br/>SQL Server and Oracle harness<br/>(in progress)"]:::exp
    B2 --> OK(["Merge allowed"]):::ok
    classDef start fill:#1E293B,stroke:#94A3B8,color:#F8FAFC
    classDef job fill:#0284C7,stroke:#38BDF8,color:#F0F9FF
    classDef exp fill:#92400E,stroke:#FBBF24,color:#FFFBEB
    classDef ok fill:#047857,stroke:#34D399,color:#ECFDF5
```

See [`docs/TESTING_AND_DEVOPS.md`](docs/TESTING_AND_DEVOPS.md). `-PdbMatrix` selects the database family for the integration suite; completing the multi-engine matrix is the first item in the [review](docs/plan/REVIEW_AND_REMEDIATION.md).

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
- [ ] Add security headers, then enforce the Content-Security-Policy
- [ ] Choose a database from the [verified tier](#database-support) and run the reservation path under your own load
- [ ] Decide how reservation claims tie to payment
- [ ] Pin container image digests and review the Kafka and MongoDB versions for support status
- [ ] Decide your LLM data policy before setting an API key
- [ ] Move to OIDC or another single sign-on and an httpOnly cookie or refresh-token flow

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
| Stock items, adjustments, append-only ledger | ✅ | Single warehouse per SKU in the UI and AI |
| Reservations on PostgreSQL: reserve, claim, release, expiry, idempotency | ✅ | Unit pool with skip-locked; 50 units per reservation |
| Reservations on other engines | 🟡 | Implemented with per-dialect SQL; see [Database support](#database-support) for what is verified |
| `COUNTER` basic mode | 🟡 | Correct for reserve; claim and release state guards are pending (see [Known limitations](#known-limitations)) |
| Admission control (`429`) | 🟡 | Implemented; per-SKU isolation and scope are being corrected |
| Stock management UI (add, edit, adjust, import, delete) | ✅ | Role-gated; server-side search, filters, sort and paging |
| Purchase orders and suppliers | ✅ | Create, approve, receive; React workspace |
| Locations API | ✅ | List and create; multi-location read path is planned |
| Product catalog (MongoDB) | ✅ | `GET` endpoints are public by design |
| Authentication and roles | 🟡 | JWT in inventory-service with in-memory login throttling, HTTP Basic in catalog-service; no SSO |
| User profile and user administration | ✅ | Self-service profile and password change; admin user, role and status management |
| Transactional outbox and Kafka events | ✅ | At least once; dead-lettered after five attempts; the only consumer logs events |
| Cluster-safe scheduled jobs (ShedLock) | ✅ | Reaper, outbox relay and cleanup jobs |
| Redis flash-sale admission gate | 🔵 | Component and tests exist; nothing calls it yet |
| AI chat, offline intent classifier | ✅ | Works without any LLM |
| AI chat, LLM mode | 🟡 | OpenAI-compatible, Gemini and Anthropic adapters; answers are checked with numeric heuristics only; context is a sample of up to 250 SKUs plus a portfolio summary |
| Demand forecasting and backtest | 🟡 | Holt linear trend with weekly factors, Croston for intermittent demand; no seasonal model fitting |
| MCP adapter | 🟡 | Five tools; not yet used by the chat path |
| Feedback capture for active learning | 🟡 | Feedback is stored; similarity retrieval (ADR 0010) is not implemented |
| Multi-location stock positions (ADR 0011) | 🔵 | Schema and entities exist; UI and AI read single-location data |
| Observability: metrics, alerts, dashboard, correlation IDs | ✅ | No distributed tracing |
| Packaging: Compose, Podman, Helm | ✅ | |
| Startup optimisation: warm-up and AppCDS image | 🟡 | Built and switchable; gains not yet independently measured |
| ERP, POS and e-commerce integrations, barcode scanning | 🔵 | CSV import only |

## Known limitations

- **Multi-engine verification is incomplete.** The integration harness currently starts one database per run and has no SQL Server, Oracle or DB2 container, MariaDB needs a migration-folder mapping and a driver, and the database type is resolved from the JDBC product name in a way that mis-selects the SQL Server and DB2 dialects. Until the fixes in the [review](docs/plan/REVIEW_AND_REMEDIATION.md) (RM-1 to RM-3) land, treat PostgreSQL as the only verified engine.
- **`COUNTER` mode is not production-safe yet.** Its release and claim steps do not check the reservation state, so releasing a claimed reservation or claiming an expired one could misstate stock (RM-4). Use the unit-pool strategy.
- **Admission control is coarse.** It reads the SKU from a query parameter although the SKU is in the request body, so all SKUs currently share one limit, and it also covers claim and release calls (RM-5).
- **Scheduled pool top-up is off by default.** It scans every item in one transaction and uses a fixed pool size, so do not enable it on a large catalogue until RM-6 is done.
- **Reservations and master stock can drift.** The reservation pool is filled from master stock when needed; a stock reduction by adjustment or import after the pool was filled can let a reservation succeed and its claim fail later. The claim step is not tied to a payment event.
- **CSV import overwrites quantities.** It does not update the reservation pool, and its ledger rows record the imported quantity rather than the difference from the previous quantity. The import wizard warns about this.
- **Item edits are last-write-wins.** `PUT /api/inventory/{sku}` does not carry a version, so two people editing the same item are not detected.
- **Event consumers.** Nothing consumes the Kafka events yet apart from a logging listener.
- **Forecasts are indicative.** There is no seasonal model fitting and the AI answer check is a numeric heuristic, so do not commit purchasing money on these numbers.
- **Security gaps.** No CSP or HSTS headers, token in `localStorage`, dev Compose ports bind to all interfaces, public default user passwords, a committed debug script with default credentials (`scripts/debug_login.py`), and a known set of third-party dependency updates (the spreadsheet export library) is pending.
- **Build needs Node.** The Gradle build runs the web UI build (`npm install`), so every Gradle task needs Node and network access.
- **Web UI.** Desktop-first; the dashboard valuation is unavailable because prices live in the catalog and are not joined into stock data.
- **Third-party LLMs.** In LLM mode, inventory context is sent to the provider you configure. Decide your data policy first.

## Roadmap

```mermaid
%%{init: {'theme':'base','themeVariables':{'fontFamily':'Inter, Segoe UI, Helvetica, Arial, sans-serif','fontSize':'15px','primaryColor':'#0284C7','primaryTextColor':'#F8FAFC','primaryBorderColor':'#38BDF8','lineColor':'#94A3B8','secondaryColor':'#6366F1','tertiaryColor':'#111827','clusterBkg':'#0F172A','clusterBorder':'#334155','edgeLabelBackground':'#0F172A','noteBkgColor':'#1E293B','noteTextColor':'#E2E8F0','noteBorderColor':'#38BDF8','actorBkg':'#0284C7','actorTextColor':'#F8FAFC','actorBorder':'#38BDF8','actorLineColor':'#475569','signalColor':'#CBD5E1','signalTextColor':'#E2E8F0','labelBoxBkgColor':'#1E293B','labelTextColor':'#E2E8F0'}}}%%
flowchart TB
    D["DONE<br/>Portable reservation core,<br/>vendor migrations,<br/>UI management workflows"]:::done --> N["NEXT<br/>Review fixes RM-1 to RM-8:<br/>DB type resolution, real<br/>multi-DB CI, COUNTER guards,<br/>admission control"]:::next --> T["THEN<br/>Correctness and security:<br/>ledger deltas, reconciliation,<br/>idempotency, cookie session,<br/>prod fail-fast"]:::then --> L["LATER<br/>Operability and platform:<br/>resilience, tracing, DLQ replay,<br/>API v1, webhooks, load tests,<br/>signed releases"]:::later
    classDef done fill:#047857,stroke:#34D399,color:#ECFDF5
    classDef next fill:#B45309,stroke:#FCD34D,color:#FFFBEB
    classDef then fill:#1D4ED8,stroke:#93C5FD,color:#EFF6FF
    classDef later fill:#6366F1,stroke:#C7D2FE,color:#fff
```

| Phase | Focus |
| :--- | :--- |
| Next: review fixes | Resolve the database type correctly, remove the PostgreSQL-only fallback, real multi-engine CI, `COUNTER` state guards, per-SKU admission control, top-up and lock-hold fixes |
| Correctness | Reservation and master-stock reconciliation, ledger deltas for imports, a stock transaction type whitelist, actor and idempotency keys on mutations |
| Security | Production fail-fast on default credentials, HttpOnly cookie session with CSRF, security headers, OIDC option, supply-chain scanning |
| Operability | Circuit breakers, OpenTelemetry tracing, dead-letter replay, runbooks and SLOs, load tests in CI |
| Platform | Versioned API with problem-details errors, inbound ERP and POS webhooks, multi-tenancy decision |
| Intelligence | Similarity-based feedback retrieval (ADR 0010), seasonal forecasting, wiring the MCP tools into the chat path |

The full sequence is in [`docs/plan/ENTERPRISE_READINESS_PLAN.md`](docs/plan/ENTERPRISE_READINESS_PLAN.md); progress is tracked in [`docs/plan/PROGRESS.md`](docs/plan/PROGRESS.md).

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
| [Architecture decision records](docs/adr/README.md) | Index of ADR 0001 onward, with status; [ADR 0021](docs/adr/0021-portable-reservation-strategies.md) covers reservation strategies and database support |
| [Enterprise-readiness plan](docs/plan/ENTERPRISE_READINESS_PLAN.md), [progress](docs/plan/PROGRESS.md), [review and remediation](docs/plan/REVIEW_AND_REMEDIATION.md) | The work plan, what is done, and the independent review |
| [Runbooks](docs/runbooks) and [performance notes](docs/perf) | Operations and startup measurements |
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
