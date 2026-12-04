# Flyway Vendor-Aware Migration & Upgrade Runbook

## Overview
Since T1.5, Flyway migrations live under vendor-specific classpath locations configured in `inventory-service/src/main/resources/application.yml`:
```yaml
spring:
  flyway:
    locations: classpath:db/migration/common,classpath:db/migration/{vendor}
```
Supported vendor folders: `postgresql/`, `mysql/`, `sqlserver/`, `oracle/`, `db2/`.

## 1. Migrating a Legacy PostgreSQL (`db/migration/V1..V6`) Installation
Legacy installations stored `V1..V6` directly in `classpath:db/migration`. Because Flyway checksums and version numbers for PostgreSQL `V1..V6` were preserved byte-for-byte when relocated to `classpath:db/migration/postgresql/`, existing PostgreSQL databases upgrade seamlessly:
1. Take a pre-upgrade `pg_dump` snapshot (see `docs/runbooks/backup-and-restore.md`).
2. Confirm `INVENTORY_DB_TYPE=POSTGRESQL` and `SPRING_FLYWAY_ENABLED=true`.
3. Deploy the new `inventory-service` image. `FlywayMigrationConfig` resolves `{vendor}` to `postgresql` (and `mariadb` maps to `mysql` syntax folder automatically).
4. Verify `flyway_schema_history` shows `V7`..`V12` applied with `success = true` and zero checksum mismatches.

## 2. Authoring New Migrations (V13+)
- **Never edit applied migrations** (`V1`..`V12`). Always create a new versioned file.
- **Every new version (`V13__*.sql`, etc.) MUST exist in all 5 vendor folders** (`postgresql`, `mysql`, `sqlserver`, `oracle`, `db2`) using that vendor's native DDL (for example, do not use `ADD COLUMN IF NOT EXISTS` in `mysql/`, `oracle/`, or `db2/`).
- Run `SchemaParityIT` (`hibernate.ddl-auto=validate`) across H2 and Testcontainers (`./gradlew :integration-tests:test -PdbMatrix=postgresql,mysql,mariadb -DrequireDocker=true`) before merging.
