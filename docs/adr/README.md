# Architecture Decision Records (ADRs)

This directory documents key architectural decisions made for the **Agentic Inventory Management System**.

## Decision Log Index

| ADR ID | Title | Status | Date |
| :--- | :--- | :---: | :--- |
| **[ADR-0001](0001-multi-database-dialect-abstraction.md)** | Multi-Database Dialect Abstraction Framework (Postgres, MySQL, Oracle, MSSQL, DB2) | Approved; superseded in part by ADR 0021 | 2026-05-15 |
| **[ADR-0002](0002-skip-locked-inventory-reservations.md)** | High-Scale Inventory Reservations via `FOR UPDATE SKIP LOCKED` | Accepted for PostgreSQL; superseded in part by ADR 0021 | 2026-05-15 |
| **[ADR-0003](0003-transactional-outbox-event-streaming.md)** | Transactional Outbox Pattern for Dual-Write ACID & Kafka Consistency | Approved | 2026-05-15 |
| **[ADR-0004](0004-polyglot-ai-agent-architecture.md)** | Polyglot Dual-Mode AI Agent (Local Scikit-Learn ML + External Cloud LLMs) | Approved | 2026-05-15 |
| **[ADR-0005](0005-flyway-schema-migration.md)** | Deterministic Schema Migration with Flyway Across SQL Dialects | Approved | 2026-05-15 |
| **[ADR-0006](0006-virtual-threads-and-stampedlock-concurrency.md)** | High-Concurrency Virtual Threads (Project Loom) & StampedLock Engine | Approved | 2026-05-20 |
| **[ADR-0007](0007-pushdown-aggregation-and-catalog-cache-resilience.md)** | Database Aggregation Pushdown & Resilient Catalog Cache Layer | Approved | 2026-05-20 |
| **[ADR-0008](0008-seasonal-forecasting-and-runtime-config.md)** | Seasonal Holt-Winters Forecasting & Zero-Downtime Dynamic Runtime Config | Approved | 2026-05-20 |
| **[ADR-0009](0009-centralized-algorithm-agnostic-hashing-framework.md)** | Centralized Algorithm-Agnostic Hashing Framework | Approved | 2026-05-20 |
| **[ADR-0010](0010-pgvector-interaction-learning-feedback-loop.md)** | pgvector Interaction Learning Feedback Loop & Active Learning Engine | Approved & Implemented | 2026-05-20 |
| **[ADR-0011](0011-multi-location-stock-positions-and-hot-sku-bucketed-counters.md)** | Multi-Location Stock Positions and Hot-SKU Bucketed Counter Architecture | Proposed | 2026-11-19 |
| **[ADR-0016](0016-httponly-cookie-session-token-architecture.md)** | HttpOnly Cookie Session vs LocalStorage JWT Architecture | Accepted (Option 2) | 2026-12-03 |
| **[ADR-0021](0021-portable-reservation-strategies.md)** | Portable Reservation Strategies and Database Support Matrix | Accepted (updated by ADR 0027) | 2026-12-02 |
| **[ADR-0022](0022-podman-first-container-lifecycle-and-resilience.md)** | Daemonless Podman-First Container Lifecycle & Industrial Resilience Architecture | Accepted | 2026-12-03 |
| **[ADR-0023](0023-session-refresh-token-architecture-and-401-403-auto-logout.md)** | Session Refresh Token Architecture and Automatic 401/403 Session Cleanup | Accepted | 2026-12-03 |
| **[ADR-0024](0024-internal-grpc-microservice-communication.md)** | Internal gRPC Microservice Communication Architecture | Accepted | 2026-12-03 |
| **[ADR-0025](0025-reservation-strategy-stock-invariants-and-pool-trimming.md)** | Reservation Strategy Stock Invariants and Pool Trimming | Accepted (`COUNTER` retired per ADR 0027) | 2026-12-04 |
| **[ADR-0026](0026-cache-ttl-jitter-and-stampede-protection.md)** | Catalog Cache TTL Jitter, Single-Flight Coalescing, and Stampede Protection | Accepted | 2026-12-04 |
| **[ADR-0027](0027-strict-skip-locked-no-fallback.md)** | Strict `SKIP LOCKED` Policy, Supported Database Matrix, and Fallback Retirement | Accepted | 2026-12-05 |
| **[ADR-0028](0028-multi-tenancy-architecture-decision.md)** | Multi-Tenancy Architecture Decision | Accepted (Decision Only) | 2026-12-04 |
| **[ADR-0029](0029-spring-boot-4-migration.md)** | Spring Boot 4 Migration Strategy | Proposed | 2026-12-30 |
