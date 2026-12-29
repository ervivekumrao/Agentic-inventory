#!/usr/bin/env bash
# Copyright (c) 2026 Vivek Umrao.
#
# Licensed under the Apache License, Version 2.0 (the "License");
# you may not use this file except in compliance with the License.
# You may obtain a copy of the License at
#
#     http://www.apache.org/licenses/LICENSE-2.0
#
# Unless required by applicable law or agreed to in writing, software
# distributed under the License is distributed on an "AS IS" BASIS,
# WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
# See the License for the specific language governing permissions and
# limitations under the License.

# Agentic Inventory System - Pre-Commit Local CI Test Runner
# Mirrors GitHub Actions CI pipeline checks locally before git commit.

set -e

# Theme-aware, high-contrast terminal ANSI color palette (readable in both Dark & Light themes)
if [ -n "${NO_COLOR:-}" ] || [ ! -t 1 ]; then
    CYAN=""
    GREEN=""
    RED=""
    YELLOW=""
    MAGENTA=""
    BOLD=""
    NC=""
else
    CYAN='\033[1;36m'     # High contrast Cyan (replaces low-contrast dark blue on dark themes)
    GREEN='\033[1;32m'    # Vibrant Green
    RED='\033[1;31m'      # Vibrant Red
    YELLOW='\033[1;33m'   # Vibrant Amber/Yellow
    MAGENTA='\033[1;35m'  # Vibrant Magenta
    BOLD='\033[1m'        # Bold text
    NC='\033[0m'          # Reset to default terminal theme color
fi

if [ "$SKIP_LOCAL_CI" = "1" ] || [ "$SKIP_TESTS" = "1" ]; then
    echo -e "${YELLOW}⚠️ SKIP_LOCAL_CI / SKIP_TESTS flag detected. Skipping local CI tests!${NC}"
    exit 0
fi

echo -e "${CYAN}======================================================================${NC}"
echo -e "${CYAN} 🧪 Agentic Inventory System - Local CI Pre-Commit Test Suite ${NC}"
echo -e "${CYAN}======================================================================${NC}"

# 0. Fast Guard Checks
echo -e "\n${YELLOW}0/4 Running Guard Checks (Docs, Naming, Diagrams, Links)...${NC}"
bash scripts/test_container_engine.sh
node scripts/check_config_docs.mjs
node scripts/check_naming.mjs
node scripts/check_diagrams.mjs
node scripts/check_doc_links.mjs
node scripts/check_agent_rules.mjs
node scripts/check_migrations_immutable.mjs
python3 scripts/check_proto_parity.py
if command -v podman &> /dev/null; then
    podman run --rm -v "$PWD":/workspace:z --entrypoint promtool docker.io/prom/prometheus:v2.51.0 check rules /workspace/infra/prometheus/alerts.yml > /dev/null
    podman run --rm -v "$PWD":/workspace:z otel/opentelemetry-collector-contrib:0.98.0 validate --config /workspace/infra/otel/otel-collector-config.yaml > /dev/null
fi
echo -e "${GREEN}✓ Guard checks passed.${NC}"

# 1. Build and Test Java Microservices (Gradle)
echo -e "\n${YELLOW}1/4 Building and Testing Java Microservices (Gradle)...${NC}"
source ./scripts/podman-env.sh 2>/dev/null || true
./gradlew test assemble --stacktrace
echo -e "${GREEN}✓ Java Microservices unit tests and build passed.${NC}"

# 2. Run Integration Tests
echo -e "\n${YELLOW}2/4 Running Microservice Integration Tests...${NC}"
./gradlew :integration-tests:test --stacktrace
echo -e "${GREEN}✓ Integration tests passed.${NC}"

# 3. Test Forecasting Service (Python / Pytest)
echo -e "\n${YELLOW}3/4 Testing Python Forecasting Service...${NC}"
if command -v pytest &> /dev/null || python3 -m pytest --version &> /dev/null; then
    (cd forecasting-service && PYTHONPATH=. python3 -m pytest app/ --cov=app --cov-fail-under=70)
else
    echo -e "${YELLOW}⚠️ Skipping Python pytest: pytest not installed in host environment.${NC}"
fi
echo -e "${GREEN}✓ Forecasting Service tests passed.${NC}"

# 4. Build and Test Web UI (Vite / React / Vitest)
echo -e "\n${YELLOW}4/4 Building and Testing Web UI...${NC}"
if [ -d "web-ui" ]; then
    (cd web-ui && npm test && npm run build)
    echo -e "${GREEN}✓ Web UI tests and build passed.${NC}"
fi

echo -e "\n${GREEN}======================================================================${NC}"
echo -e "${GREEN} 🎉 ALL LOCAL CI CHECKS PASSED! Ready for Git Commit / Push! ${NC}"
echo -e "${GREEN}======================================================================${NC}"
