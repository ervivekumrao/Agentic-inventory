# ADR 0025: Reservation Strategy Stock Invariants and Pool Trimming

## Status
Accepted

## Context
The system supports dual reservation allocation strategies:
1. `UNIT_POOL_SKIP_LOCKED`: Pre-allocates granular unit rows (`InventoryReservationUnit`) in status `AVAILABLE` or `RESERVED` for non-blocking reservations via `FOR UPDATE SKIP LOCKED`.
2. `COUNTER`: Atomic decrement on master item `quantity` and increment on master item `reservedQuantity` for databases or configurations where unit pooling is disabled or unsupported.

A stock level mismatch could arise if master item `quantity` drops (due to negative stock adjustments, bulk imports, or counter mode reservations) while surplus `AVAILABLE` unit pool rows remain in the database.

## Decision
1. **Definition of Master Quantity**:
   - In `UNIT_POOL_SKIP_LOCKED` mode: Master item `quantity` represents total physical stock on hand. `AVAILABLE` pool units + `RESERVED` pool units MUST NOT exceed master `quantity`.
   - In `COUNTER` mode: Master item `quantity` represents available stock for reservation. `reservedQuantity` represents held counter reservations.
2. **Pool Invariant Enforcement**:
   - Enforce invariant `AVAILABLE units + RESERVED units <= quantity` across strategy transitions, stock adjustments, and imports.
   - Any negative stock adjustment or bulk import that reduces stock below total `RESERVED` units is rejected with an `IllegalArgumentException`.
3. **Surplus Pool Trimming (`PoolTrimmer`)**:
   - Introduce `PoolTrimmer` to delete surplus `AVAILABLE` unit pool rows whenever master `quantity` decreases or counter reservations are allocated.
   - Batch deletion queries execute safely without subquery `LIMIT` clauses to remain 100% portable across PostgreSQL, MySQL, MariaDB, SQL Server, Oracle, and DB2.

## Consequences
- Guarantees zero stock over-selling or claim-time `IllegalStateException` after stock decreases or strategy switches.
- Preserves strict lock order: Unit pool -> Reservation header -> Master inventory row.
