# ADR 0029: Spring Boot 4 Migration Strategy

- **Status:** Proposed (awaiting human approval)
- **Date:** 2026-12-30

## Context

The repository currently runs on **Spring Boot `3.5.16`** (`gradle/libs.versions.toml`), whose free community support ended on **30 June 2026** (along with Spring Framework 6.2 and Spring Security 6.5). Trivy may start flagging CVEs in Spring Boot 3.5 transitive dependencies with no free fix.

We must **not** target Spring Boot `4.0.x` (its free support ends **31 December 2026**). Instead, when this migration executes, pick the **newest supported `4.x` minor line** at that time and record its exact version and end-of-support date in this ADR before starting `MIG-3`.

## Decision

Execute the upgrade to Spring Boot `4.x` in staged, reversible cards (`MIG-2` through `MIG-6`) on a dedicated branch, after `HD-8` (migration upgrade IT) and `HD-9` (architecture & OpenAPI contract guards) are in place.

### Major platform changes to expect

- **Spring Framework 7** (API/annotation removals, nullability/configuration changes)
- **Spring Security 7** (filter chain, CSRF, JWT, and method security adjustments)
- **Jackson 3** (serialization, RFC 7807 `ProblemDetail` output, HMAC webhook payloads, Kafka payloads)
- **Modular starters** (use compatibility/"classic" starters and the properties migrator first in `MIG-3`, then move to modular starters in `MIG-6`)

### Dependencies that must be verified for Spring Boot 4.x compatibility before `MIG-3`

All current versions below come from `gradle/libs.versions.toml` and `inventory-service/build.gradle.kts`:

| Dependency | Current version | Notes |
|---|---|---|
| `org.springframework.boot` | `3.5.16` | Target newest supported `4.x` (not `4.0.x`) |
| `org.springdoc:springdoc-openapi-starter-webmvc-ui` | `2.9.1` | `3.3.0` already verified to pull `spring-boot-web-server:4.2.0`; align with target Boot `4.x` |
| `org.testcontainers` | `1.21.4` | Verify compatibility with Boot `4.x` & Gradle `9.9.4` |
| `org.springframework.kafka:spring-kafka` | Boot-managed | Verify Kafka serialization & consumer/DLQ behavior with Jackson 3 |
| `net.devh:grpc-*-spring-boot-starter` | `3.1.0.RELEASE` | Confirm Boot `4.x` support or plan alternative gRPC starter |
| `net.javacrumbs.shedlock:shedlock-*` | `5.16.0` | Confirm Boot `4.x` / Spring Framework 7 support |
| `org.flywaydb:flyway-*` | Boot-managed | Confirm compatibility across all 5 vendor modules (`postgresql`, `mysql`, `sqlserver`, `oracle`, `db2`) |
| `io.github.resilience4j:resilience4j-spring-boot3` | `2.3.0` | Move to Boot `4.x` compatible artifact/line |
| `com.querydsl:querydsl-sql` | `5.1.0` | Verify Jakarta/Spring Framework 7 compatibility |
| `com.fasterxml.jackson.core:*` | `2.23.0` | Plan Jackson 3 migration (`MIG-4`) with before/after JSON snapshot tests |

### Known deprecations already spotted on `3.5.16` (for `MIG-2`)

- `inventory-service/src/test/java/com/ai/inventory/ChaosResilienceTest.java:76,79` — `@MockBean` is deprecated and marked for removal.
- `inventory-service/src/test/java/com/ai/inventory/security/hash/HashingTest.java` — uses or overrides a deprecated API.

## Staged execution plan

1. **MIG-1 (this ADR):** Review and approve target `4.x` line, EOS date, and verified dependency matrix.
2. **MIG-2:** Fix all deprecation warnings while still on `3.5.16`.
3. **MIG-3:** Branch upgrade to target `4.x` using compatibility starters, properties migrator, and matching `springdoc 3.x`.
4. **MIG-4:** Jackson 3 verification (serialization, `ProblemDetail`, webhook signatures, Kafka payloads) with before/after JSON tests.
5. **MIG-5:** Spring Security 7 verification (filter chain, CSRF, JWT, method security, login/refresh/CSRF e2e).
6. **MIG-6:** Replace classic starters with modular starters; update docs, Docker images, and Helm chart.

## Rollback plan

Because `MIG-3` through `MIG-6` run on a dedicated branch, rollback prior to merge is simply abandoning/reverting the branch. Post-merge rollback reverts the merge commit back to `3.5.16` + `springdoc 2.9.1` (no Flyway schema changes are required for the framework upgrade itself).
