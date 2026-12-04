# Outbox Relay Scaling & Dead-Letter Replay Runbook

## Architecture
- `OutboxRelayService` polls `outbox_events` every 2 seconds under a distributed ShedLock (`OutboxRelayService_relayPendingEvents`), claiming batches of 50 rows via `OutboxClaimDao` (`SKIP LOCKED` on capable databases or conditional updates elsewhere) and publishing to Kafka topic `inventory-stock-events`.
- Events that fail JSON deserialization or exceed 5 delivery attempts transition to `DEAD_LETTER`.
- Downstream consumers (`InventoryEventConsumer`) persist `event_id` in `consumed_events` (`V12__kafka_consumed_events.sql`) to guarantee idempotent processing across replays and consumer rebalances.

## Scaling & Tuning
1. **Multi-replica safety:** Keep ShedLock enabled (`app.shedlock.enabled=true`) so concurrent pods coordinate cleanup and claim windows cleanly.
2. **High-throughput relay:** Increase batch size in `OutboxRelayService` or run dedicated relay workers using `OutboxClaimDao.lockPendingOutboxEvents` with distinct `SKIP LOCKED` partitions.
3. **Monitoring alerts:** Watch `TransactionalOutboxQueueLagHigh` (`inventory_outbox_events_processed_total{status="FAILED"}`) in Prometheus (`infra/prometheus/alerts.yml`).

## Inspecting & Replaying Dead-Letter Events
1. **Via Admin API (`ROLE_ADMIN`):**
   - List dead-letter events: `GET /api/admin/outbox/dead-letters`
   - Replay a single event: `POST /api/admin/outbox/dead-letters/{id}/replay`
   - Replay all dead-letter events: `POST /api/admin/outbox/dead-letters/replay-all`
2. **Via Web UI:** Navigate to **Log Governance / Admin** -> **Dead-Letter Outbox Replay** panel and click **Replay** or **Replay All** (include CSRF cookie/header for browser sessions).
3. Replayed rows reset to `status = 'PENDING'` and `retry_count = 0` and are picked up on the next relay cycle without duplicating consumer side effects (`consumed_events` deduplication).
