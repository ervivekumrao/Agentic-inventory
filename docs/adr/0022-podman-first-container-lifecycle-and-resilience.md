# ADR 0022: Daemonless Podman-First Container Lifecycle & Industrial Resilience Architecture

## Status
Accepted

## Context
The application infrastructure relies on multi-container deployments across development, staging, and production environments. Previously, container engine discovery and lifecycle operations were uncoordinated:
1. Engine selection did not consistently prioritize rootless, daemonless Podman (`podman compose` / `podman-compose`) over Docker.
2. Microservices lacked explicit graceful shutdown windows (`stop_grace_period`), exposing virtual threads and HTTP connections to abrupt `SIGKILL` termination before Spring Boot's 30-second graceful shutdown completed.
3. Microservice containers lacked explicit rolling update policies (`deploy.update_config`), CPU/Memory resource constraints, and health-gated startup dependencies (`condition: service_healthy`).
4. Automation scripts (`setup.sh` and `reload_service.sh`) lacked explicit lifecycle management subcommands (`stop`, `restart`, `reload --rolling`).

## Decision

1. **Podman-First Container Engine Discovery**:
   - Automation scripts (`setup.sh`, `reload_service.sh`) strictly discover and prioritize Podman (`podman compose` / `podman-compose`) whenever installed on Linux, macOS, or WSL.
   - Docker (`docker compose` / `docker-compose`) is retained strictly as an unprivileged developer fallback when Podman is absent.

2. **Graceful Shutdown Window (`stop_grace_period: 30s`)**:
   - `stop_grace_period: 30s` is configured across `inventory-service`, `catalog-service`, `forecasting-service`, and proxy layers in Compose manifests. This matches Spring Boot's `server.shutdown: graceful` (30s) to allow active requests, outbox events, and virtual threads to drain before container termination.

3. **Health-Gated Service Dependencies & Zero-Downtime Rolling Updates**:
   - Service dependencies in Compose manifests require `condition: service_healthy` (e.g. `forecasting-service` waits for healthy `inventory-service` and `catalog-service`).
   - Microservices declare `deploy.update_config` (`order: start-first`, `parallelism: 1`, `delay: 10s`) and `deploy.restart_policy` (`condition: on-failure`).

4. **Resource Constraints & Limits**:
   - Containers declare explicit CPU and Memory limits/reservations (`inventory-service`: 1.5GB limit / 512MB reservation; `catalog-service`: 1.0GB limit / 256MB reservation; `forecasting-service`: 1.0GB limit / 256MB reservation) to prevent OOM cascades.

5. **Lifecycle Management CLI**:
   - `./scripts/setup.sh stop [all | profile]` gracefully stops containers without deleting volumes or state.
   - `./scripts/setup.sh restart [service | profile | all]` executes graceful container restarts.
   - `./scripts/reload_service.sh [service | all]` executes zero-downtime rebuilds and reloads.

## Consequences
### Positive
- **Rootless Container Security**: Podman operates daemonless with UID mapping, eliminating host root privileges.
- **Graceful Shutdown Integrity**: Prevents connection drops and interrupted outbox events during deployments.
- **System Stability**: Resource bounds and health-gated ordering prevent startup race conditions and OOM thrashing.

### Negative
- **Stop Latency**: Shutdown commands (`stop`, `down`) wait up to 30 seconds for Spring Boot and FastAPI microservices to drain active connections before container termination.
