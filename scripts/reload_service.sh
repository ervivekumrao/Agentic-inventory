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

# Agentic Inventory System - Module Container Reload Utility
# Applies code changes to running Podman/Docker containers without bringing down databases or brokers.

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
    RED='\033[1;31m'      # High contrast Red
    YELLOW='\033[1;33m'   # Vibrant Amber/Yellow
    MAGENTA='\033[1;35m'  # Vibrant Magenta
    BOLD='\033[1m'        # Bold text
    NC='\033[0m'          # Reset to default terminal theme color
fi

SERVICE_NAME=$1

USAGE="Usage: ./scripts/reload_service.sh [inventory-service | catalog-service | forecasting-service | all]"

if [ -z "$SERVICE_NAME" ]; then
    echo "❌ Error: Service name required."
    echo "$USAGE"
    exit 1
fi

COMPOSE_FILE="infra/compose.dev.yml"

# Detect container engine and compose CLI command (Podman is default)
detect_container_engine() {
    source "$(dirname "$0")/lib/container-engine.sh"
    resolve_container_engine || exit 1
    DOCKER_COMPOSE="$COMPOSE_BIN"

    if [ "$CONTAINER_BIN" = "podman" ]; then
        if [ ! -f "$HOME/.config/containers/registries.conf" ]; then
            mkdir -p "$HOME/.config/containers"
            cat <<'REG_EOF' > "$HOME/.config/containers/registries.conf"
unqualified-search-registries = ["docker.io"]
REG_EOF
        fi
        if command -v systemctl &> /dev/null; then
            systemctl --user start podman.socket &> /dev/null || true
        fi
    fi
}

detect_container_engine

if [ -f ".env" ]; then
    ENV_ARG="--env-file .env"
else
    ENV_ARG=""
fi

case "$SERVICE_NAME" in
    inventory-service)
        echo "🔄 Rebuilding & applying changes to [inventory-service] via $DOCKER_COMPOSE..."
        ./gradlew :inventory-service:bootJar -x test
        $DOCKER_COMPOSE $ENV_ARG -f $COMPOSE_FILE up -d --build inventory-service
        echo "✅ [inventory-service] updated and running!"
        ;;
    catalog-service)
        echo "🔄 Rebuilding & applying changes to [catalog-service] via $DOCKER_COMPOSE..."
        ./gradlew :catalog-service:bootJar -x test
        $DOCKER_COMPOSE $ENV_ARG -f $COMPOSE_FILE up -d --build catalog-service
        echo "✅ [catalog-service] updated and running!"
        ;;
    forecasting-service)
        echo "🔄 Rebuilding & applying changes to [forecasting-service] via $DOCKER_COMPOSE..."
        $DOCKER_COMPOSE $ENV_ARG -f $COMPOSE_FILE up -d --build forecasting-service
        echo "✅ [forecasting-service] updated and running!"
        ;;
    all)
        echo "🔄 Rebuilding & applying changes to ALL microservices via $DOCKER_COMPOSE..."
        ./gradlew :inventory-service:bootJar :catalog-service:bootJar -x test
        $DOCKER_COMPOSE $ENV_ARG -f $COMPOSE_FILE up -d --build
        echo "✅ All microservices updated and running!"
        ;;
    *)
        echo "❌ Unknown service: $SERVICE_NAME"
        echo "$USAGE"
        exit 1
        ;;
esac
