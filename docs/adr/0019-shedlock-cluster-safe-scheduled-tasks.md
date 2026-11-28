# ADR 0019: ShedLock for Cluster-Safe Scheduled Tasks

## Context
When `inventory-service` runs in a multi-instance cluster (e.g. Kubernetes with multiple replicas), scheduled background tasks—such as the transactional outbox publisher (`OutboxPublisher`), unit pool replenishment (`UnitPoolReplenishmentTask`), and expired reservation reaper (`AutoReaperTask`)—execute concurrently on every instance. Without distributed synchronization, multiple instances process identical outbox events or reservation rows simultaneously, leading to race conditions and duplicate processing.

## Decision
Integrate `ShedLock` (`shedlock-spring` & `shedlock-provider-jdbc-template`) using JDBC lock provider (`shedlock` table) to guarantee single-instance execution for all scheduled background jobs across the cluster.

## Consequences
- **Concurrency Safety:** Ensures exactly one node executes a scheduled task at any given time.
- **Failover Resilient:** Automatically releases locks when `lockAtMostFor` expires if a node crashes mid-execution.
- **Flyway Migration:** Requires a database migration (`V6__create_shedlock_table.sql`) creating the `shedlock` table.
