# ADR 0025: Reservation Strategy Stock Invariants and Pool Trimming

## Status
Accepted (`COUNTER` mode subsequently retired per [ADR 0027](0027-non-skip-locked-fast-path-decision.md))

## Context
Originally the system supported dual reservation allocation strategies (`UNIT_POOL_SKIP_LOCKED` and `COUNTER`). Under [ADR 0027](0027-non-skip-locked-fast-path-decision.md), `COUNTER` fallback was retired in favor of strict `UNIT_POOL_SKIP_LOCKED` across all supported engines, while unit-pool stock invariants and `PoolTrimmer` remain active:
1. `UNIT_POOL_SKIP_LOCKED`: Pre-allocates granular unit rows (`InventoryReservationUnit`) in status `AVAILABLE` or `RESERVED` for non-blocking reservations via `FOR UPDATE SKIP LOCKED` (and dialect equivalents).

A stock level mismatch could arise if master item `quantity` drops (due to negative stock adjustments or bulk imports) while surplus `AVAILABLE` unit pool rows remain in the database.

## Decision
1. **Definition of Master Quantity**:
   - In `UNIT_POOL_SKIP_LOCKED` mode: Master item `quantity` represents total physical stock on hand. `AVAILABLE` pool units + `RESERVED` pool units MUST NOT exceed master `quantity`.
2. **Pool Invariant Enforcement**:
   - Enforce invariant `AVAILABLE units + RESERVED units <= quantity` across stock adjustments and imports.
   - Any negative stock adjustment or bulk import that reduces stock below total `RESERVED` units is rejected with an `IllegalArgumentException`.
3. **Surplus Pool Trimming (`PoolTrimmer`)**:
   - Introduce `PoolTrimmer` to delete surplus `AVAILABLE` unit pool rows whenever master `quantity` decreases.
   - Batch deletion queries execute safely without subquery `LIMIT` clauses to remain 100% portable across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and DB2.

## Consequences
- Guarantees zero stock over-selling or claim-time `IllegalStateException` after stock decreases.
- Preserves strict lock order: Unit pool -> Reservation header -> Master inventory row.
