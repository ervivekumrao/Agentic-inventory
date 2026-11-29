# ADR 0020: Actuator Management Endpoint Isolation and CORS Origin Hardening

## Status
Proposed (GATE - Awaiting Approval)

## Context
Currently, `inventory-service` exposes management endpoints (`/actuator/prometheus`, `/actuator/loggers`, `/actuator/health`) on the primary HTTP port (8081). Furthermore, management CORS configuration defaults to wildcard `allowed-origins: "*"` in `application.yml`. Exposing operational metrics and actuator interfaces publicly on the main application port with wildcard CORS poses security risks including metric enumeration and cross-origin telemetry access.

## Proposed Options

### Option 1: Separate Internal Management Port (Recommended)
- Configure `management.server.port: 8085` in `application.yml` so actuator management traffic is exposed on an internal management port isolated from public client traffic.
- Update Kubernetes Service definitions and Helm templates to expose port 8085 internally for Prometheus scraping.

### Option 2: CORS Origin Hardening
- Restrict `management.endpoints.web.cors.allowed-origins` from `*` to configurable application origins (`${APP_CORS_ALLOWED_ORIGINS:http://localhost:8080,http://localhost:3000}`).
- Require network security policy or internal authentication headers for `/actuator/prometheus` scraping.

## Migration & Rollback Plan
- **Migration**: Deploy updated `application.yml` and Helm template values exposing management port 8085. Update Prometheus scrape configuration targets.
- **Rollback**: Revert `management.server.port` back to default (same as server port 8081) if scraping fails during rollout.
