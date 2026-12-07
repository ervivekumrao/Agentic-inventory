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

# Agentic Inventory System - Unified Setup & Management Utility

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

COMPOSE_FILE="infra/docker-compose.dev.yml"
ENV_FILE=".env"

# Detect container engine and compose CLI command (Podman is default)
detect_container_engine() {
    # Ensure Podman has unqualified-search-registries configured for docker.io
    if [ ! -f "$HOME/.config/containers/registries.conf" ]; then
        mkdir -p "$HOME/.config/containers"
        cat <<'REG_EOF' > "$HOME/.config/containers/registries.conf"
unqualified-search-registries = ["docker.io"]
REG_EOF
    fi

    if [ -n "$COMPOSE_CMD" ]; then
        DOCKER_COMPOSE="$COMPOSE_CMD"
        echo "📦 Using custom container compose command: $DOCKER_COMPOSE"
        return
    fi

    # Explicit engine override
    if [ "$CONTAINER_ENGINE" = "docker" ]; then
        if command -v docker-compose &> /dev/null; then
            DOCKER_COMPOSE="docker-compose"
        elif command -v docker &> /dev/null; then
            DOCKER_COMPOSE="docker compose"
        else
            echo "❌ Error: CONTAINER_ENGINE=docker was specified, but Docker was not found on this system."
            exit 1
        fi
        echo "📦 Using container engine: $DOCKER_COMPOSE (explicitly selected)"
        return
    fi

    if [ "$CONTAINER_ENGINE" = "podman" ]; then
        if command -v podman &> /dev/null && podman compose version &> /dev/null 2>&1; then
            DOCKER_COMPOSE="podman compose"
        elif command -v podman-compose &> /dev/null; then
            DOCKER_COMPOSE="podman-compose"
        else
            echo "❌ Error: CONTAINER_ENGINE=podman was specified, but Podman was not found."
            echo "   Please install Podman:"
            echo "     - Ubuntu/Debian: sudo apt update && sudo apt install -y podman podman-compose"
            echo "     - Fedora/RHEL:   sudo dnf install -y podman podman-compose"
            echo "     - macOS:         brew install podman podman-compose"
            exit 1
        fi
        echo "📦 Using container engine: $DOCKER_COMPOSE"
        if command -v systemctl &> /dev/null; then
            systemctl --user start podman.socket &> /dev/null || true
        fi
        return
    fi

    # Default is Podman
    if command -v podman &> /dev/null && podman compose version &> /dev/null 2>&1; then
        DOCKER_COMPOSE="podman compose"
        echo "📦 Using default container engine: $DOCKER_COMPOSE"
        if command -v systemctl &> /dev/null; then
            systemctl --user start podman.socket &> /dev/null || true
        fi
    elif command -v podman-compose &> /dev/null; then
        DOCKER_COMPOSE="podman-compose"
        echo "📦 Using default container engine: $DOCKER_COMPOSE"
        if command -v systemctl &> /dev/null; then
            systemctl --user start podman.socket &> /dev/null || true
        fi
    else
        # Podman is not detected. Check for Docker fallback.
        local has_docker=false
        local docker_cmd=""

        if command -v docker-compose &> /dev/null; then
            has_docker=true
            docker_cmd="docker-compose"
        elif command -v docker &> /dev/null; then
            has_docker=true
            docker_cmd="docker compose"
        fi

        if [ "$has_docker" = true ]; then
            echo "=========================================================================="
            echo "⚠️  Notice: Podman is the default container engine for this project, but"
            echo "   Podman was not detected on your system."
            echo ""
            echo "   👉 Recommended: Install Podman for daemonless, rootless containers:"
            echo "      - Ubuntu/Debian: sudo apt update && sudo apt install -y podman podman-compose"
            echo "      - Fedora/RHEL:   sudo dnf install -y podman podman-compose"
            echo "      - macOS:         brew install podman podman-compose && podman machine init && podman machine start"
            echo ""
            echo "   🐳 Docker detected ($docker_cmd). Continuing with Docker..."
            echo "=========================================================================="
            DOCKER_COMPOSE="$docker_cmd"
        else
            echo "=========================================================================="
            echo "❌ Error: No container engine found!"
            echo "   Podman is the default container engine for this project."
            echo ""
            echo "   Please install Podman:"
            echo "     - Ubuntu/Debian: sudo apt update && sudo apt install -y podman podman-compose"
            echo "     - Fedora/RHEL:   sudo dnf install -y podman podman-compose"
            echo "     - macOS:         brew install podman podman-compose && podman machine init && podman machine start"
            echo ""
            echo "   Alternatively, install Docker or set COMPOSE_CMD=\"...\""
            echo "=========================================================================="
            exit 1
        fi
    fi
}

detect_container_engine

usage() {
    echo -e "${CYAN}==================================================${NC}"
    echo -e "${CYAN} Agentic Inventory Management System - Setup Utility${NC}"
    echo -e "${CYAN}==================================================${NC}"
    echo -e "Usage: ${BOLD}./scripts/setup.sh [command] [db_type] [options]${NC}"
    echo ""
    echo -e "${YELLOW}Commands:${NC}"
    echo "  fresh [db_type]        Destroy existing env (including volumes) and create fresh (seeds data)"
    echo "  up [db_type]           Start environment (does not re-seed by default)"
    echo "  stop                   Gracefully stop all running containers (preserves volumes & state)"
    echo "  restart [service]      Gracefully restart containers or specific service"
    echo "  destroy                Stop and remove containers (preserves volumes)"
    echo "  clean                  Clean all containers, volumes, networks, and images related to project"
    echo "  reload [service]       Rebuild and reload service(s) (inventory-service, catalog-service, forecasting-service, all)"
    echo "  seed                   Run sample data seeding manually"
    echo "  train                  Generate dataset & retrain ML intent classifier"
    echo "  test                   Run complete pre-commit local CI test suite"
    echo ""
    echo -e "${YELLOW}Supported DB Types:${NC}"
    echo "  postgres (default), mssql, mysql, oracle, db2"
    echo ""
    echo -e "${YELLOW}Supported Container Engines:${NC}"
    echo "  Podman (default). Falls back to Docker with notification if Podman is not found."
    echo "  Override with CONTAINER_ENGINE=podman|docker or COMPOSE_CMD=\"...\""
    echo ""
    echo -e "${YELLOW}Custom Environment Variables (optional):${NC}"
    echo "  DB_PORT, DB_USER, DB_PASSWORD, CONTAINER_ENGINE, COMPOSE_CMD"
    echo ""
    echo -e "${YELLOW}Examples:${NC}"
    echo "  ./scripts/setup.sh fresh postgres"
    echo "  ./scripts/setup.sh fresh mssql"
    echo "  ./scripts/setup.sh reload inventory-service"
    echo "  ./scripts/setup.sh clean"
    exit 1
}

generate_jwt_secret() {
    if command -v openssl &> /dev/null; then
        openssl rand -hex 32
    elif command -v python3 &> /dev/null; then
        python3 -c "import secrets; print(secrets.token_hex(32))"
    else
        tr -dc A-Za-z0-9 </dev/urandom | head -c 64
    fi
}

generate_forecasting_key() {
    if command -v openssl &> /dev/null; then
        openssl rand -hex 16
    elif command -v python3 &> /dev/null; then
        python3 -c "import secrets; print(secrets.token_hex(16))"
    else
        tr -dc A-Za-z0-9 </dev/urandom | head -c 32
    fi
}

configure_env() {
    local db_type=$1
    if [ -z "$db_type" ]; then
        db_type="postgres"
    fi

    local existing_jwt=""
    local existing_fc=""
    if [ -f "$ENV_FILE" ]; then
        existing_jwt=$(grep ^APP_JWT_SECRET= "$ENV_FILE" | cut -d= -f2- || true)
        existing_fc=$(grep ^FORECASTING_API_KEY= "$ENV_FILE" | cut -d= -f2- || true)
    fi

    local jwt_secret="${APP_JWT_SECRET:-${existing_jwt:-$(generate_jwt_secret)}}"
    local forecasting_key="${FORECASTING_API_KEY:-${existing_fc:-$(generate_forecasting_key)}}"

    echo "⚙️ Configuring environment for DB: $db_type..."

    case "$db_type" in
        postgres)
            cat <<EOF > $ENV_FILE
COMPOSE_PROFILES=postgres
INVENTORY_DB_TYPE=POSTGRESQL
APP_JWT_SECRET=$jwt_secret
FORECASTING_API_KEY=$forecasting_key
ALLOW_INSECURE_DEV=false
SPRING_DATASOURCE_URL=jdbc:postgresql://postgres:5432/inventory
SPRING_DATASOURCE_USERNAME=${DB_USER:-inventory}
SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD:-inventory}
SPRING_DATASOURCE_DRIVER_CLASS_NAME=org.postgresql.Driver
SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.PostgreSQLDialect
DB_PORT=${DB_PORT:-5433}
DB_USER=${DB_USER:-inventory}
DB_PASSWORD=${DB_PASSWORD:-inventory}
REDIS_PORT=${REDIS_PORT:-6381}
EOF
            ;;
        mssql)
            cat <<EOF > $ENV_FILE
COMPOSE_PROFILES=mssql
INVENTORY_DB_TYPE=MSSQL
APP_JWT_SECRET=$jwt_secret
FORECASTING_API_KEY=$forecasting_key
ALLOW_INSECURE_DEV=false
SPRING_DATASOURCE_URL=jdbc:sqlserver://mssql:${DB_PORT:-1433};databaseName=master;trustServerCertificate=true;encrypt=true
SPRING_DATASOURCE_USERNAME=${DB_USER:-sa}
SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD:-Password123!}
SPRING_DATASOURCE_DRIVER_CLASS_NAME=com.microsoft.sqlserver.jdbc.SQLServerDriver
SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.SQLServerDialect
DB_PORT=${DB_PORT:-1433}
DB_USER=${DB_USER:-sa}
DB_PASSWORD=${DB_PASSWORD:-Password123!}
EOF
            ;;
        mysql)
            cat <<EOF > $ENV_FILE
COMPOSE_PROFILES=mysql
INVENTORY_DB_TYPE=MYSQL
APP_JWT_SECRET=$jwt_secret
FORECASTING_API_KEY=$forecasting_key
ALLOW_INSECURE_DEV=false
SPRING_DATASOURCE_URL=jdbc:mysql://mysql:${DB_PORT:-3306}/inventory?useSSL=false&allowPublicKeyRetrieval=true
SPRING_DATASOURCE_USERNAME=${DB_USER:-inventory}
SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD:-inventory}
SPRING_DATASOURCE_DRIVER_CLASS_NAME=com.mysql.cj.jdbc.Driver
SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.MySQLDialect
DB_PORT=${DB_PORT:-3306}
DB_USER=${DB_USER:-inventory}
DB_PASSWORD=${DB_PASSWORD:-inventory}
EOF
            ;;
        oracle)
            cat <<EOF > $ENV_FILE
COMPOSE_PROFILES=oracle
INVENTORY_DB_TYPE=ORACLE
APP_JWT_SECRET=$jwt_secret
FORECASTING_API_KEY=$forecasting_key
ALLOW_INSECURE_DEV=false
SPRING_DATASOURCE_URL=jdbc:oracle:thin:@oracle:${DB_PORT:-1521}/FREEPDB1
SPRING_DATASOURCE_USERNAME=${DB_USER:-inventory}
SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD:-inventory}
SPRING_DATASOURCE_DRIVER_CLASS_NAME=oracle.jdbc.OracleDriver
SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.OracleDialect
DB_PORT=${DB_PORT:-1521}
DB_USER=${DB_USER:-inventory}
DB_PASSWORD=${DB_PASSWORD:-inventory}
EOF
            ;;
        db2)
            cat <<EOF > $ENV_FILE
COMPOSE_PROFILES=db2
INVENTORY_DB_TYPE=DB2
APP_JWT_SECRET=$jwt_secret
FORECASTING_API_KEY=$forecasting_key
ALLOW_INSECURE_DEV=false
SPRING_DATASOURCE_URL=jdbc:db2://db2:${DB_PORT:-50000}/invdb
SPRING_DATASOURCE_USERNAME=${DB_USER:-db2inst1}
SPRING_DATASOURCE_PASSWORD=${DB_PASSWORD:-Password123!}
SPRING_DATASOURCE_DRIVER_CLASS_NAME=com.ibm.db2.jcc.DB2Driver
SPRING_JPA_PROPERTIES_HIBERNATE_DIALECT=org.hibernate.dialect.DB2Dialect
DB_PORT=${DB_PORT:-50000}
DB_USER=${DB_USER:-db2inst1}
DB_PASSWORD=${DB_PASSWORD:-Password123!}
EOF
            ;;
        *)
            echo "❌ Unknown DB type: $db_type"
            exit 1
            ;;
    esac
    echo "✅ Environment configured for $db_type in $ENV_FILE"
}

# Parse command
COMMAND=$1
SHIFT_ARG=$2

# Handle legacy/direct DB type argument (e.g. ./scripts/setup.sh postgres)
if [ "$COMMAND" = "postgres" ] || [ "$COMMAND" = "mssql" ] || [ "$COMMAND" = "mysql" ] || [ "$COMMAND" = "oracle" ] || [ "$COMMAND" = "db2" ]; then
    DB_TYPE=$COMMAND
    COMMAND="fresh" # Default direct call to fresh setup & seed for convenience
elif [ -z "$COMMAND" ]; then
    usage
else
    DB_TYPE=$SHIFT_ARG
fi

case "$COMMAND" in
    fresh|recreate)
        if [ -z "$DB_TYPE" ]; then
            DB_TYPE="postgres"
        fi
        echo "🔄 Destroying existing environment (including volumes) and creating fresh [DB: $DB_TYPE]..."
        configure_env "$DB_TYPE"
        $DOCKER_COMPOSE --profile "*" --env-file $ENV_FILE -f $COMPOSE_FILE down -v --remove-orphans 2>/dev/null || true
        echo "🔨 Building Java microservice JARs..."
        ./gradlew :inventory-service:bootJar :catalog-service:bootJar -x test
        echo "🚀 Starting containers..."
        $DOCKER_COMPOSE --profile "$DB_TYPE" --env-file $ENV_FILE -f $COMPOSE_FILE up --build -d
        echo "🌱 Seeding initial sample data for new environment..."
        python3 scripts/seed_data.py
        echo "🎉 Fresh environment setup completed successfully!"
        ;;
    up)
        if [ -z "$DB_TYPE" ] && [ ! -f "$ENV_FILE" ]; then
            DB_TYPE="postgres"
            configure_env "$DB_TYPE"
        elif [ -n "$DB_TYPE" ]; then
            configure_env "$DB_TYPE"
        fi

        COMPOSE_ARGS=()
        if [ -f "$ENV_FILE" ]; then
            COMPOSE_ARGS+=(--env-file "$ENV_FILE")
        fi

        echo "🚀 Starting environment..."
        $DOCKER_COMPOSE --profile "${DB_TYPE:-postgres}" "${COMPOSE_ARGS[@]}" -f "$COMPOSE_FILE" up --build -d

        # Check if user passed --seed
        if [[ "$*" == *"--seed"* ]]; then
            echo "🌱 Seeding data as requested..."
            python3 scripts/seed_data.py
        else
            echo "ℹ️ Started environment (data seeding skipped by default)."
            echo "   To seed data manually, run: ./scripts/setup.sh seed"
        fi
        echo "✅ Environment running!"
        ;;
    stop)
        echo "🛑 Gracefully stopping all containers..."
        COMPOSE_ARGS=()
        if [ -f "$ENV_FILE" ]; then
            COMPOSE_ARGS+=(--env-file "$ENV_FILE")
        fi
        $DOCKER_COMPOSE --profile "*" "${COMPOSE_ARGS[@]}" -f "$COMPOSE_FILE" stop
        echo "✅ Containers stopped gracefully."
        ;;
    restart)
        SERVICE_NAME=$2
        COMPOSE_ARGS=()
        if [ -f "$ENV_FILE" ]; then
            COMPOSE_ARGS+=(--env-file "$ENV_FILE")
        fi
        if [ -n "$SERVICE_NAME" ] && [ "$SERVICE_NAME" != "all" ]; then
            echo "🔄 Gracefully restarting [$SERVICE_NAME]..."
            $DOCKER_COMPOSE "${COMPOSE_ARGS[@]}" -f "$COMPOSE_FILE" restart "$SERVICE_NAME"
            echo "✅ [$SERVICE_NAME] restarted."
        else
            echo "🔄 Gracefully restarting all containers..."
            $DOCKER_COMPOSE --profile "*" "${COMPOSE_ARGS[@]}" -f "$COMPOSE_FILE" restart
            echo "✅ All containers restarted."
        fi
        ;;
    destroy)
        echo "🛑 Stopping and removing containers (preserving volumes)..."
        $DOCKER_COMPOSE --profile "*" -f $COMPOSE_FILE down
        echo "✅ Environment destroyed (volumes preserved)."
        ;;
    clean)
        echo "🧹 Cleaning all containers, volumes, networks, and images related to project..."
        $DOCKER_COMPOSE --profile "*" -f $COMPOSE_FILE down -v --rmi local --remove-orphans 2>/dev/null || true
        if [ -f "$ENV_FILE" ]; then
            rm -f "$ENV_FILE"
        fi
        echo "✅ Project completely cleaned!"
        ;;
    reload)
        SERVICE_NAME=$2
        if [ -z "$SERVICE_NAME" ]; then
            SERVICE_NAME="all"
        fi
        ./scripts/reload_service.sh "$SERVICE_NAME"
        ;;
    seed)
        python3 scripts/seed_data.py
        ;;
    train)
        echo "🧠 Generating in-depth training dataset and retraining ML Intent Classifier..."
        python3 scripts/generate_training_data.py
        python3 forecasting-service/train_classifier.py
        echo "✅ ML Intent Classifier model retrained and updated successfully!"
        ;;
    test|ci)
        ./scripts/ci_test_local.sh
        ;;
    *)
        echo "❌ Unknown command: $COMMAND"
        usage
        ;;
esac
