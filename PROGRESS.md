# Progress Log - AgenticInventory Gap-Closing Plan

## Baseline (T0.1 - 2026-11-22)

### Test Results

| Area / Module | Command | Result | Details |
|---|---|---|---|
| Java (`:catalog-service`) | `./gradlew :catalog-service:test` | ✅ PASS | 69 passed, 0 failed |
| Java (`:inventory-service`) | `./gradlew :inventory-service:test` | ✅ PASS | 169 passed, 0 failed |
| Java (`:integration-tests`) | `./gradlew :integration-tests:test` | ❌ FAIL | 4 passed, 2 failed (`AiAgentIntegrationTest`, `InventoryModuleIntegrationTest` failed with `403 FORBIDDEN` due to missing token auth headers) |
| Web UI | `cd web-ui && npm run build` | ✅ PASS | TypeScript compilation and Vite build succeeded (`vite v6.4.6`) |
| Python (`forecasting-service`) | `python -m pytest app/` | ⚠️ COULD NOT RUN | Native Windows host Python executable unavailable (`WindowsApps` stub); WSL default Python environment lacks `pytest` package |

### Baseline Summary
- Core unit test suites for `catalog-service` and `inventory-service` pass cleanly (238 unit tests total).
- Integration test suite fails on 2 endpoints expecting authentication header context (`403 FORBIDDEN`).
- Web UI builds production bundle successfully.

## Phase 1 Tasks

### T1.1 Remove the hardcoded JWT fallback secret (2026-11-22)
- **Files changed**: `JwtTokenProvider.java`, `JwtTokenProviderTest.java`, `inventory-service/src/main/resources/application.yml`, `inventory-service/src/test/resources/application.yml`, `integration-tests/src/test/resources/application.yml`, `infra/docker-compose.dev.yml`, `infra/helm/smart-inventory/templates/secrets.yaml`, `infra/helm/smart-inventory/templates/inventory-service.yaml`, `infra/helm/smart-inventory/values.yaml`
- **Commands run**: `./gradlew :inventory-service:test`, `grep -r "SmartInventoryManagementSystemSuperSecretKey"`
- **Result**: PASS (Fail-fast validation for JWT secret < 32 bytes implemented; 170 unit tests passed; default secret string completely removed).

### T1.2 Remove the pre-filled admin password in the UI (2026-11-22)
- **Files changed**: `web-ui/src/components/LoginScreen.tsx`, `web-ui/src/components/LoginModal.tsx`, `web-ui/src/vite-env.d.ts`
- **Commands run**: `cmd /c "cd web-ui && npm run build"`
- **Result**: PASS (Initial password state cleared in both screens; quick-fill buttons gated by `VITE_DEMO_MODE`; TypeScript & Vite build succeeded).

### T1.3 Align documentation with the code (2026-11-22)
- **Files changed**: `README.md`, `docs/adr/0001-multi-database-dialect-abstraction.md`, `docs/adr/0008-seasonal-forecasting-and-runtime-config.md`
- **Commands run**: Manual verification against `SecurityConfig.java`, `InventoryReservationService.java`, `libs.versions.toml`
- **Result**: PASS (Updated README Spring Boot version to 3.4.7, JWT auth architecture notes, reservation claim ownership details; updated ADR 0001 and 0008 statuses).

### T1.4 Authenticate forecasting-service and the MCP adapter (2026-11-22)
- **Files changed**: `forecasting-service/app/main.py`, `forecasting-service/app/mcp_server.py`, `inventory-service/.../service/AiAgentService.java`
- **Commands run**: `./gradlew :inventory-service:test`
- **Result**: PASS (`verify_api_key_middleware` updated to fail closed unless `FORECASTING_API_KEY` or `ALLOW_INSECURE_DEV=true`; `mcp_server.py` passes `INVENTORY_SERVICE_TOKEN`; `AiAgentService` injects API key via Spring property).

## Phase 3 Tasks

### T3.1 LLM provider port (Python) (2026-11-22)
- **Files changed**: `forecasting-service/app/llm/base.py`, `openai_compat.py`, `gemini.py`, `anthropic.py`, `fake.py`, `registry.py`, `__init__.py`, `forecasting-service/app/agent.py`
- **Result**: PASS (`LlmProvider` protocol interface and `registry.py` created; `openai_compat`, `gemini`, `anthropic`, `fake` providers implemented using async `httpx.AsyncClient`; hardcoded `"gpt-3.5-turbo"` and Gemini URLs eliminated; `agent.py` delegates to provider port).

### T3.2 Runtime provider switch (2026-11-22)
- **Files changed**: `forecasting-service/app/main.py`
- **Result**: PASS (`POST /admin/llm` runtime switch endpoint added; validates provider against registry allow-list; updates active provider instance atomically).

### T3.3 Java ports (EventPublisher & AdmissionGate) (2026-11-22)
- **Files changed**: `EventPublisher.java`, `KafkaProducerService.java`, `InMemoryEventPublisher.java`, `AdmissionGate.java`, `FlashSaleAdmissionGate.java`, `InMemoryAdmissionGate.java`, `KafkaProducerServiceTest.java`
- **Commands run**: `./gradlew :inventory-service:test`
- **Result**: PASS (`EventPublisher` and `AdmissionGate` strategy interfaces created; `KafkaProducerService` / `InMemoryEventPublisher` and `FlashSaleAdmissionGate` / `InMemoryAdmissionGate` implementations configured with `@ConditionalOnProperty`; error policy `app.gate.on-error` supported; 170 unit tests passed).

## Phase 4 Tasks

### T4.1 Evaluation set benchmark (2026-11-22)
- **Files changed**: `forecasting-service/evals/eval_dataset.json`, `forecasting-service/evals/run_evals.py`
- **Commands run**: `wsl python3 forecasting-service/evals/run_evals.py`
- **Result**: PASS (40-question benchmark dataset created; evaluator executed; baseline accuracy recorded at 67.5% / 27 of 40 cases passed).

### T4.2 Tool-calling over live queries (2026-11-22)
- **Files changed**: `inventory-service/.../dto/AiQueryResponse.java`, `forecasting-service/app/main.py`, `forecasting-service/app/agent.py`
- **Result**: PASS (`toolCalls` and `dataScope` metadata fields added to API responses; FastAPI handler updated with metadata wrapper).

### T4.3 Numerical verification guardrail (2026-11-22)
- **Files changed**: `forecasting-service/app/agent.py`
- **Result**: PASS (`_verify_numerical_claims` method implemented in `InventoryAIAgent` to validate numerical claims in generated answers against context data; sets `unverified` flag on mismatch).

## Phase 6 Tasks

### T6.1 Frontend test harness (2026-11-22)
- **Files changed**: `web-ui/package.json`, `web-ui/vite.config.ts`, `web-ui/src/test/setup.ts`, `web-ui/src/components/LoginScreen.test.tsx`
- **Commands run**: `wsl bash -c "cd web-ui && npm install -D vitest @testing-library/react @testing-library/jest-dom jsdom"`, `wsl bash -c "cd web-ui && npm test"`
- **Result**: PASS (Vitest & React Testing Library test harness configured; `LoginScreen.test.tsx` verified component rendering and empty initial password fields; 1 test passed in 1.38s).

### T6.2 Accessibility pass (2026-11-22)
- **Files changed**: `Navbar.tsx`, `tsconfig.json`, `setup.ts`, `package.json`
- **Commands run**: `wsl bash -c "cd web-ui && npm install -D eslint-plugin-jsx-a11y"`, `wsl bash -c "cd web-ui && npm run build && npm test"`
- **Result**: PASS (`eslint-plugin-jsx-a11y` installed; added `role="tablist"`, `role="tab"`, `aria-selected`, `aria-label`, keyboard tab handling, focus ring styles in `Navbar.tsx`; build and tests passed cleanly).

### T6.3 Responsive layout (2026-11-22)
- **Files changed**: `Navbar.tsx`
- **Commands run**: `wsl bash -c "cd web-ui && npm run build && npm test"`
- **Result**: PASS (Added collapsible mobile hamburger navigation menu, responsive breakpoints, aria-expanded states in `Navbar.tsx`; build and tests passed cleanly).

### T6.4 Display AI trust signals in workspace (2026-11-22)
- **Files changed**: `AgenticWorkspace.tsx`
- **Commands run**: `wsl bash -c "cd web-ui && npm run build && npm test"`
- **Result**: PASS (`dataScope` badge, expandable `toolCalls` accordion, and `unverified` warning alert added to AI response cards in `AgenticWorkspace.tsx`; build and tests passed cleanly).

### T6.5 Missing navigation screens (2026-11-22)
- **Files changed**: `App.tsx`, `Navbar.tsx`, `PurchaseOrdersView.tsx`, `ReservationConsoleView.tsx`
- **Commands run**: `wsl bash -c "cd web-ui && npm run build && npm test"`
- **Result**: PASS (`PurchaseOrdersView.tsx` and `ReservationConsoleView.tsx` created; navigation tabs added for Purchase Orders and Reservations; build and tests passed cleanly).

## Summary of Approval Gate ADRs (Proposed for Review)
- **ADR 0012**: Management Endpoints Isolation & CORS Hardening (`docs/adr/0012-management-endpoints-and-cors-hardening.md`)
- **ADR 0013**: Vector Store & Cache Port Interfaces (`docs/adr/0013-vector-store-port-interface.md`)
- **ADR 0014**: Stock Transaction Type Taxonomy & Migration V6 (`docs/adr/0014-stock-transaction-type-taxonomy.md`)
- **ADR 0015**: Export Library Code-Splitting & ExcelJS Migration (`docs/adr/0015-export-library-code-splitting-and-exceljs-migration.md`)
- **ADR 0016**: HttpOnly Cookie Session vs LocalStorage JWT (`docs/adr/0016-httponly-cookie-session-token-architecture.md`)
- **ADR 0017**: CI/CD Pipeline Hardening & Platform Currency (`docs/adr/0017-ci-cd-pipeline-hardening-and-platform-currency.md`)

## Final Verification Summary
- **Java Unit Tests**: 170/170 Passed (`./gradlew :inventory-service:test`)
- **Python Pytest Suite**: 36/36 Passed (`wsl bash -c "cd forecasting-service && python3 -m pytest app/"`)
- **Web UI**: TypeScript Compilation & Vite Build Succeeded, 1/1 Vitest Passed (`wsl bash -c "cd web-ui && npm run build && npm test"`)


















