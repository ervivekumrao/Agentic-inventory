# ADR 0017: CI/CD Pipeline Hardening and Platform Currency

## Status
Proposed (GATE - Awaiting Approval)

## Context
The continuous integration pipeline (`.github/workflows/ci.yml`) currently triggers on `main`, `master`, `feature/**`, `bugfix/**` branches, omitting task execution branches (`arch/**`). Furthermore, CI only executes Java unit tests and Python pytest, omitting Web UI TypeScript compilation and Vitest unit testing, cross-service integration tests (`:integration-tests:test`), dependency vulnerability scanning (`npm audit`), and Kafka KRaft mode migration.

## Proposed Changes

### 1. CI Workflow Branch Triggers & Web UI Job
- Add `"arch/**"` to `on.push.branches` trigger matrix in `.github/workflows/ci.yml`.
- Add Node.js 20 environment setup and `cd web-ui && npm ci && npm run build && npm test` job step.
- Add `npm audit` and `pip-audit` security vulnerability scanning steps.

### 2. Kafka KRaft Migration
- Remove deprecated Zookeeper dependency (`zookeeper:9092`) from `infra/docker-compose.dev.yml`, Helm charts, and Podman manifests in favor of Kafka native KRaft mode.

## Migration & Rollback Plan
- **Migration**: Commit updated `.github/workflows/ci.yml` with `arch/**` triggers and Node.js testing job.
- **Rollback**: Revert `ci.yml` if external runner dependencies fail during automated builds.
