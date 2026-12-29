#!/usr/bin/env bash
# Copyright (c) 2026 Vivek Umrao. Licensed under the Apache License, Version 2.0.
# Shared container engine selection for all local scripts.
#
# Rule: Podman is ALWAYS the default. Docker is used ONLY when the person
# explicitly sets CONTAINER_ENGINE=docker. There is no automatic fallback.
#
# Usage:
#   source "$(dirname "${BASH_SOURCE[0]}")/lib/container-engine.sh"
#   resolve_container_engine || exit 1
#   $COMPOSE_BIN -f "$COMPOSE_FILE" up -d     # for compose commands
#   $CONTAINER_BIN ps                         # for plain engine commands
#
# Result variables: CONTAINER_BIN (podman|docker|custom), COMPOSE_BIN, CONTAINER_ENGINE_SOURCE

resolve_container_engine() {
  CONTAINER_BIN=""
  COMPOSE_BIN=""
  CONTAINER_ENGINE_SOURCE=""

  # 1. Full manual override (the person owns the command).
  if [ -n "${COMPOSE_CMD:-}" ]; then
    COMPOSE_BIN="$COMPOSE_CMD"
    CONTAINER_BIN="${COMPOSE_CMD%% *}"
    CONTAINER_ENGINE_SOURCE="COMPOSE_CMD override"
    return 0
  fi

  # 2. Podman is the default. Docker only when asked for by name.
  case "${CONTAINER_ENGINE:-podman}" in
    podman)
      if command -v podman >/dev/null 2>&1 && podman compose version >/dev/null 2>&1; then
        CONTAINER_BIN="podman"; COMPOSE_BIN="podman compose"
      elif command -v podman >/dev/null 2>&1 && command -v podman-compose >/dev/null 2>&1; then
        CONTAINER_BIN="podman"; COMPOSE_BIN="podman-compose"
      else
        echo "ERROR: Podman with compose support is required (the project default)." >&2
        echo "       Install: sudo apt install -y podman podman-compose   (see docs/PODMAN_MIGRATION.md)" >&2
        echo "       This script never falls back to Docker. To use Docker on purpose, run with CONTAINER_ENGINE=docker." >&2
        return 1
      fi
      if [ -n "${CONTAINER_ENGINE:-}" ]; then
        CONTAINER_ENGINE_SOURCE="CONTAINER_ENGINE=podman"
      else
        CONTAINER_ENGINE_SOURCE="default"
      fi
      ;;
    docker)
      if command -v docker >/dev/null 2>&1 && docker compose version >/dev/null 2>&1; then
        CONTAINER_BIN="docker"; COMPOSE_BIN="docker compose"
      elif command -v docker >/dev/null 2>&1 && command -v docker-compose >/dev/null 2>&1; then
        CONTAINER_BIN="docker"; COMPOSE_BIN="docker-compose"
      else
        echo "ERROR: CONTAINER_ENGINE=docker was requested, but Docker with compose was not found." >&2
        return 1
      fi
      CONTAINER_ENGINE_SOURCE="CONTAINER_ENGINE=docker (explicit)"
      ;;
    *)
      echo "ERROR: CONTAINER_ENGINE must be 'podman' or 'docker' (got '${CONTAINER_ENGINE}')." >&2
      return 1
      ;;
  esac

  echo "Container engine: $COMPOSE_BIN  [$CONTAINER_ENGINE_SOURCE]"
  return 0
}
