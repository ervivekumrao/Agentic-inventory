#!/usr/bin/env bash
# Copyright (c) 2026 Vivek Umrao. Licensed under the Apache License, Version 2.0.
# Unit test suite for shared container engine selection logic.
set -e

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ENGINE_SCRIPT="$SCRIPT_DIR/lib/container-engine.sh"

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

create_stub() {
  local dir="$1"
  local name="$2"
  local content="${3:-#!/bin/sh\nexit 0}"
  mkdir -p "$dir"
  printf "$content" > "$dir/$name"
  chmod +x "$dir/$name"
}

run_test() {
  local test_name="$1"
  local path_dir="$2"
  local env_var="$3"
  local expected_rc="$4"
  local expected_bin="$5"

  local out_rc
  local out_bin
  local res

  res=$(env -i PATH="$path_dir" CONTAINER_ENGINE="$env_var" COMPOSE_CMD="$COMPOSE_CMD_OVERRIDE" /bin/bash -c "source '$ENGINE_SCRIPT'; resolve_container_engine >/dev/null 2>&1; echo rc=\$? bin=\$CONTAINER_BIN")
  out_rc=$(echo "$res" | sed -n 's/.*rc=\([0-9]*\).*/\1/p')
  out_bin=$(echo "$res" | sed -n 's/.*bin=\(.*\)/\1/p')

  if [ "$out_rc" != "$expected_rc" ] || [ "$out_bin" != "$expected_bin" ]; then
    echo "FAIL: $test_name (expected rc=$expected_rc bin=$expected_bin, got rc=$out_rc bin=$out_bin)"
    exit 1
  fi
  echo "PASS: $test_name"
}

# Setup directory cases
# 1. Podman + docker
DIR_BOTH="$TMP_DIR/both"
create_stub "$DIR_BOTH" "podman" '#!/bin/sh
if [ "$1" = "compose" ] && [ "$2" = "version" ]; then exit 0; fi
exit 0'
create_stub "$DIR_BOTH" "docker" '#!/bin/sh
if [ "$1" = "compose" ] && [ "$2" = "version" ]; then exit 0; fi
exit 0'

# 2. Docker only
DIR_DOCKER="$TMP_DIR/docker_only"
create_stub "$DIR_DOCKER" "docker" '#!/bin/sh
if [ "$1" = "compose" ] && [ "$2" = "version" ]; then exit 0; fi
exit 0'

# 3. Podman only
DIR_PODMAN="$TMP_DIR/podman_only"
create_stub "$DIR_PODMAN" "podman" '#!/bin/sh
if [ "$1" = "compose" ] && [ "$2" = "version" ]; then exit 0; fi
exit 0'

# 5. Podman without compose sub-cmd, podman-compose present
DIR_PODMAN_COMPOSE="$TMP_DIR/podman_compose"
create_stub "$DIR_PODMAN_COMPOSE" "podman" '#!/bin/sh
if [ "$1" = "compose" ]; then exit 1; fi
exit 0'
create_stub "$DIR_PODMAN_COMPOSE" "podman-compose" '#!/bin/sh
exit 0'

# 6. Nothing
DIR_EMPTY="$TMP_DIR/empty"
mkdir -p "$DIR_EMPTY"

# Run tests
COMPOSE_CMD_OVERRIDE=""
run_test "1. Podman and Docker installed, no setting" "$DIR_BOTH" "" "0" "podman"
run_test "2. Only Docker installed, no setting" "$DIR_DOCKER" "" "1" ""
run_test "3. Only Podman installed" "$DIR_PODMAN" "" "0" "podman"
run_test "4. CONTAINER_ENGINE=docker" "$DIR_BOTH" "docker" "0" "docker"
run_test "5. Podman with podman-compose" "$DIR_PODMAN_COMPOSE" "" "0" "podman"
run_test "6. Nothing installed" "$DIR_EMPTY" "" "1" ""
run_test "7. CONTAINER_ENGINE=foo" "$DIR_BOTH" "foo" "1" ""

COMPOSE_CMD_OVERRIDE="nerdctl compose"
run_test "8. COMPOSE_CMD override" "$DIR_BOTH" "" "0" "nerdctl"

echo "SUCCESS: all container engine selector tests passed."
