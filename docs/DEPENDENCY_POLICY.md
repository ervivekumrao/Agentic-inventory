# Dependency Update Policy

This policy defines how dependencies and toolchains are updated in Agentic Inventory so that automated updates never silently break `main`.

## Update rules

- **Patch and minor updates:** Allowed via weekly Dependabot PRs grouped by ecosystem (`.github/dependabot.yml`, `open-pull-requests-limit: 5`). Merge **one PR at a time** only after CI passes.
- **Major updates:** Never bundled into another task or merged automatically. Every major update must be its own card with:
  1. Proof that the target version exists and is compatible with the current platform (for example, `springdoc` 3.x requires Spring Boot 4.x, not 3.5.x).
  2. Explicit approval from the repository maintainer.
  3. A documented rollback plan (commit revert or wrapper/pin restore).
- **High-risk packages ignored for major updates in Dependabot:**
  - Gradle: `org.springframework.boot*`, `org.springdoc*`, `gradle-wrapper`
  - npm: `typescript`, `vite`
- **Container images:** Pinned tags (no `:latest`). Dependabot monitors `/inventory-service`, `/catalog-service`, `/forecasting-service`, and `/infra`.
- **No drive-by version bumps:** Never change the Gradle wrapper, Spring Boot, springdoc, TypeScript, or any major version inside a card about something else.

## Last verified versions

| Tool / Library | Version | Source |
|---|---|---|
| Gradle wrapper | `9.9.4` | `gradle/wrapper/gradle-wrapper.properties` |
| Spring Boot | `3.5.16` | `gradle/libs.versions.toml` |
| springdoc | `2.9.1` | `gradle/libs.versions.toml` |
| Java | `21` | `catalog-service/build.gradle.kts`, `.github/workflows/ci.yml` |
| Node.js | `22` | `.github/workflows/ci.yml` |
| TypeScript | `~7.0.2` | `web-ui/package.json` |
| Vite | `^6.1.0` (built `6.4.6`) | `web-ui/package.json` |
| Python | `3.11` | `.github/workflows/ci.yml` |
