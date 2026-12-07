# ADR 0028: Multi-Tenancy Architecture Decision

## Status
Accepted (Decision Only — Implementation Deferred Post-Phase 6)

## Context
As Agentic Inventory transitions toward enterprise SaaS and multi-business-unit deployments, we must decide how tenant isolation will be structured across the polyglot stack (`inventory-service` relational persistence across 5 JDBC vendors, `catalog-service` MongoDB, `forecasting-service` Python, Redis caches, and Kafka topics).

Three models were evaluated:

| Option | Isolation Model | Pros | Cons / Risks | Estimated Cost |
|---|---|---|---|---|
| **1. Shared DB + `tenant_id` discriminator + Hibernate `@Filter`** | Logical row-level isolation inside shared tables | Lowest infrastructure cost; single Flyway migration stream across all 5 JDBC vendors; fast onboarding | High blast radius on missing filter/native SQL (`OutboxClaimDao`, `ReservationUnitLockDao`, `StockReconciliationService`); noisy-neighbor pool contention | Medium code refactoring across all native DAOs + strict TenantContext enforcement tests |
| **2. Schema-per-tenant in shared DB cluster** | Separate DB schema/catalog per tenant | Strong SQL isolation; per-tenant Flyway schema history; easier tenant export | Connection pool explosion on Hikari/PgBouncer (`N_tenants * N_pods`); uneven support across MySQL (database=schema), Oracle (user/PDB), SQL Server, DB2 | High operational complexity + custom multi-datasource Flyway runner |
| **3. Single-tenant deployment per customer (Namespace / DB-per-customer)** | Dedicated Kubernetes namespace/Helm release + isolated DB credentials per tenant | Zero noisy-neighbor risk; zero risk of cross-tenant SQL leak in native `SKIP LOCKED`/vendor DAOs; works identically across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, DB2, MongoDB, and Redis | Higher baseline compute cost per small tenant (~$40–$120/mo per small cluster) | Low engineering effort (already supported by Helm values & `existingSecret` pattern) |

## Decision
1. **Near-Term Enterprise Deployment Standard:** Adopt **Option 3 (Single-tenant deployment per customer via isolated Kubernetes namespace and Helm release)** for all Phase 6+ enterprise customers. Our native vendor SQL (`ReservationUnitLockDao`, `OutboxClaimDao`, `BulkDataImporter`, `StockPositionBucketRepository`) and MongoDB/Redis keyspaces require zero invasive tenant-key rewrites to maintain strong physical isolation, SOC2/GDPR data residency, and predictable flash-sale Hikari pool budgets.
2. **Future Shared-SaaS Tier Trigger:** Revisit **Option 1 (`tenant_id` column + PostgreSQL Row-Level Security / Hibernate `@Filter`)** *only* when customer volume reaches >= 25 small/SMB tenants where idle per-tenant DB overhead exceeds engineering cost, and restrict shared multi-tenant SaaS strictly to PostgreSQL (using PostgreSQL RLS as defense-in-depth alongside Hibernate filters).
3. **Scope Boundary:** No `tenant_id` schema columns or Hibernate filters are implemented in Phase 6 (`T6.3`).

## Consequences
- Zero cross-tenant leakage surface in flash-sale reservation paths or reconciliation queries.
- Per-customer backups, restore drills (`docs/runbooks/backup-and-restore.md`), and JWT secret rotation (`docs/runbooks/jwt-secret-rotation.md`) remain cleanly isolated.
