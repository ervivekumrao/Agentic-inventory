## Description

Provide a brief summary of the changes made in this pull request and the problem being solved.

## Changes Included

- [ ] Code modifications follow the project guidelines in [`CONTRIBUTING.md`](../CONTRIBUTING.md)
- [ ] Commit message titles use plain imperative sentences without type prefixes (e.g. `Add owner filter...`)
- [ ] Tests added or updated for all new behavior

## Pre-Commit Evidence & Local CI Results

Attach or paste output from `./scripts/ci_test_local.sh`:

- [ ] All 7 guard checks passed (`check_config_docs`, `check_naming`, `check_diagrams`, `check_doc_links`, `check_agent_rules`, `check_proto_parity`, `test_container_engine`)
- [ ] Java Microservices tests & build passed (`./gradlew check assemble -PskipWebUi`)
- [ ] Python Pytest suite passed (`pytest app/ --cov=app --cov-fail-under=70`)
- [ ] Web UI Vitest suite & production build passed (`cd web-ui && npm test && npm run build`)

## Checklist

- [ ] No secrets or `.env` files committed
- [ ] Flyway migrations updated across all 5 vendor folders (`postgresql`, `mysql`, `sqlserver`, `oracle`, `db2`) if schema changed
- [ ] Documentation updated in `docs/` and `README.md`
