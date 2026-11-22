# ADR 0014: Explicit Stock Transaction Type Taxonomy and Migration V6

## Status
Proposed (GATE - Awaiting Approval)

## Context
Currently, `StockTransaction` entity records stock movements using loose unconstrained strings (`IN`, `OUT`, `ADJUSTMENT`, `INITIAL`, `RESERVATION_CLAIM`). `SalesHistoryAggregationService` infers sales demand by checking for any negative `quantityChange < 0`. Consequently, stock write-offs due to damage, internal warehouse transfers, and inventory shrinkage are misclassified as customer sales demand, skewing forecasting models and replenishment calculations.

## Proposed Changes

### 1. Explicit Transaction Type Taxonomy
Define standard enum `StockTransactionType`:
- `SALE`: Customer purchases and order fulfillments (sales demand).
- `RESERVATION_CLAIM`: Confirmed claimed flash-sale reservations (sales demand).
- `ADJUSTMENT`: Manual stock count adjustments and reconciliations.
- `DAMAGE`: Damaged, defective, or expired stock write-offs.
- `TRANSFER_OUT`: Inventory transfers out to secondary warehouse facilities.
- `RETURN`: Customer returns or restocked items.
- `INITIAL`: Initial stock onboarding and setup.

### 2. Database Migration (`V6__stock_transaction_type_taxonomy.sql`)
- Add check constraint or index on `transaction_type` column in `stock_transactions`.
- Backfill legacy `OUT` records to `SALE` or `ADJUSTMENT`.
- Update `SalesHistoryAggregationService` query to aggregate exclusively from `SALE` and `RESERVATION_CLAIM` types.

## Migration & Rollback Plan
- **Migration**: Execute Flyway `V6__stock_transaction_type_taxonomy.sql`.
- **Rollback**: Drop check constraint and restore aggregation fallback to `quantityChange < 0` if legacy data compatibility issues occur.
