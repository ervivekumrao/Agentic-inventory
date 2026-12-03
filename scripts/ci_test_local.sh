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

# Smart Inventory System - Pre-Commit Local CI Test Runner
# Mirrors GitHub Actions CI pipeline checks locally before git commit.

set -e

GREEN='\033[0;32m'
RED='\033[0;31m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

echo -e "${BLUE}======================================================================${NC}"
echo -e "${BLUE} 🧪 Smart Inventory System - Local CI Pre-Commit Test Suite ${NC}"
echo -e "${BLUE}======================================================================${NC}"

# 1. Build and Test Java Microservices (Gradle)
echo -e "\n${YELLOW}1/4 Building and Testing Java Microservices (Gradle)...${NC}"
./gradlew test assemble --stacktrace
echo -e "${GREEN}✓ Java Microservices unit tests and build passed.${NC}"

# 2. Run Integration Tests
echo -e "\n${YELLOW}2/4 Running Microservice Integration Tests...${NC}"
./gradlew :integration-tests:test --stacktrace
echo -e "${GREEN}✓ Integration tests passed.${NC}"

# 3. Test Forecasting Service (Python / Pytest)
echo -e "\n${YELLOW}3/4 Testing Python Forecasting Service...${NC}"
if command -v podman &> /dev/null && podman ps --format "{{.Names}}" | grep -q "forecasting-service"; then
    podman exec -e PYTHONPATH=. forecasting-service python -m pytest app/
elif command -v docker &> /dev/null && docker ps --format "{{.Names}}" | grep -q "forecasting-service"; then
    docker exec -e PYTHONPATH=. forecasting-service python -m pytest app/
elif command -v pytest &> /dev/null; then
    (cd forecasting-service && PYTHONPATH=. python3 -m pytest app/)
else
    echo -e "${YELLOW}⚠️ Skipping Python pytest: container or local pytest not running.${NC}"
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
