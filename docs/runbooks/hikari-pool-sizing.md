# HikariCP Connection Pool Sizing & Graceful Shutdown Runbook

## Core Sizing Formula
With Java 21 virtual threads enabled (`spring.threads.virtual.enabled=true`), thousands of HTTP requests can enter concurrently, while database connections remain bounded by `HIKARI_MAX_POOL_SIZE` (default `30`).
- **Baseline formula:** `pool_size = (db_cpu_cores * 2) + effective_spindle_count` (typically `15–40` per service replica; never exceed `db_max_connections / total_replicas`).
- **Admission bulkhead alignment (`ReservationAdmission`):** Keep `inventory.reservation.max-concurrent` (default `20`) strictly below `HIKARI_MAX_POOL_SIZE` (default `30`) so normal reads (`/api/inventory`, login, reconciliation) always retain reserved connection headroom during flash sales.

## Per-Database Guidelines
| Engine | Recommended Pool Size / Replica | Connection Timeout | Notes |
|---|---|---|---|
| **PostgreSQL** | `20–30` (or `15–20` behind PgBouncer) | `5000 ms` | Use `pgbouncer` in transaction mode for high pod counts. |
| **MySQL 8.4 / MariaDB 11** | `20–30` | `5000 ms` | `READ COMMITTED` enforced on reservation transactions to prevent gap-lock deadlocks. |
| **Microsoft SQL Server** | `15–25` | `5000 ms` | Monitor lock escalations under `UPDLOCK, READPAST, ROWLOCK`. |
| **Oracle / IBM DB2** | `10–20` | `5000 ms` | Experimental; size conservatively relative to licensed session limits. |

## Graceful Shutdown & Readiness
- `server.shutdown: graceful` with `spring.lifecycle.timeout-per-shutdown-phase: 30s` ensures `SIGTERM` stops accepting new traffic while allowing in-flight transactions to commit or roll back cleanly.
- Readiness group (`readinessState,db,capabilityProbe`) fails immediately if the database is unreachable or `UNIT_POOL_SKIP_LOCKED` is forced on an unsupported engine.
- Watch Prometheus alert `HikariConnectionPoolExhaustion` (`hikaricp_pending_threads > 5`).
