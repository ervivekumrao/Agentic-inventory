# ADR 0026: Catalog Cache TTL Jitter, Single-Flight Coalescing, and Stampede Protection

## Status
Accepted

## Context
Concurrent client requests calling catalog endpoints during cache expiry windows could trigger a thundering herd (cache stampede), over-subscribing internal microservice connections and degrading catalog service responsiveness.

## Decision
1. **Catalog Cache Policies**:
   - **TTL with Jitter**: Configurable default TTL (5 minutes) randomized with `±20%` jitter to prevent synchronized cache expiration across microservice replicas.
   - **Single-Flight Coalescing**: Concurrent callers requesting catalog metadata during cache expiration coalesce on a single background refresh attempt.
   - **Stale-While-Revalidate & Stale-If-Error**: On upstream catalog service or network errors, stale catalog snapshots are served for up to `1 hour` (`max-stale`).
   - **Failure Backoff**: Failed upstream refreshes trigger an exponential/jittered backoff window (`failure-backoff: 15s`), suppressing redundant upstream calls.
2. **Metrics & Telemetry**:
   - Record Micrometer counter `catalog.cache.refresh{result=ok|fail|stale_served}` for operational monitoring.

## Consequences
- Prevents thundering herd stampedes under high request concurrency.
- Ensures microservice resiliency during catalog service outages or transient network partitions.
