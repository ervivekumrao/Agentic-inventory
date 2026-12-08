#!/usr/bin/env bash
# Source this file: source ./scripts/podman-env.sh
# Points Testcontainers at the Podman socket. (The variable is called DOCKER_HOST
# because Testcontainers requires that name; it does not use Docker.)
systemctl --user start podman.socket >/dev/null 2>&1 || true
export DOCKER_HOST="unix:///run/user/$(id -u)/podman/podman.sock"
export TESTCONTAINERS_RYUK_DISABLED=true
