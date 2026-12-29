# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to imperative commit title standards.

## [Unreleased]

### Added
- Enforce Podman container engine parity and consolidate compose configurations
- Shared container engine selector script (`scripts/lib/container-engine.sh`) and test suite (`scripts/test_container_engine.sh`)
- Automated agent rule parity checker (`scripts/check_agent_rules.mjs`) in local CI and GitHub Actions
- Podman socket helper (`scripts/podman-env.sh`) for Testcontainers integration testing
- Pre-commit `commit-msg` hook rejecting Conventional Commit prefixes in commit titles
- Documentation for `CONTAINER_ENGINE` and `COMPOSE_CMD` configuration options in `docs/CONFIGURATION.md`
- Security policy (`SECURITY.md`), contribution guidelines (`CONTRIBUTING.md`), `CODEOWNERS`, and PR template

### Changed
- Consolidated Compose specification onto `infra/compose.dev.yml` and removed duplicate compose files
- Updated setup and reload scripts to use Podman-first engine selector without fallback
- SQL Server baseline migrations rewritten before the first release; recreate any existing SQL Server dev database
