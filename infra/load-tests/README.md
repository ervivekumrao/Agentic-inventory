# Agentic Inventory Flash-Sale Load Tests (T7.2)

This directory contains the k6 flash-sale concurrency and SLO verification suite.

## Scenario (`k6-flash-sale.js`)

1. **`setup()`**: Authenticates via CSRF + `/api/auth/login` and creates a hot SKU (`HOT_STOCK` default `2000` units).
2. **`flash_sale_burst`**: Ramps up to `2000` concurrent virtual users (`BURST_VUS`) calling `POST /api/inventory/reservations/reserve` against the hot SKU.
3. **`steady_reads`**: Runs steady `GET /api/inventory?page=0&size=25` traffic alongside the burst.
4. **`teardown()`**: Calls `GET /api/admin/reconciliation` (`driftedSkus === 0`), checks `GET /api/inventory/reservations/pool/{sku}`, and checks `hikaricp_connections_pending` on `/actuator/prometheus`.

## Local Execution

```bash
k6 run \
  -e BASE_URL=http://localhost:8081 \
  -e HOT_STOCK=2000 \
  -e BURST_VUS=2000 \
  infra/load-tests/k6-flash-sale.js
```

Note: All reservation traffic uses strict `UNIT_POOL_SKIP_LOCKED` across supported database versions (PostgreSQL 12+, MySQL 8.0+, MariaDB 10.6+, SQL Server 2012+ / 2016+ recommended, Oracle 19c+, IBM Db2 11.5.4+ row-organized tables). Run throughput SLO gates against `PostgreSQL` or other `CERTIFIED`/`SUPPORTED` engines.
