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

set -euo pipefail

# Fallback-Chain Entrypoint for Container Startup
# APPCDS_MODE=baked (default) -> use baked archive /app/cds/app.jsa
# APPCDS_MODE=off            -> boot with no archive

MODE=${APPCDS_MODE:-"baked"}
ARCHIVE_FILE="/app/cds/app.jsa"

JVM_FLAGS=("-XX:MaxRAMPercentage=75.0" "-XX:InitialRAMPercentage=50.0")

if compgen -G "/app/drivers/*.jar" > /dev/null; then
  echo "[Entrypoint] External JDBC drivers detected in /app/drivers; launching via PropertiesLauncher"
  exec java "${JVM_FLAGS[@]}" -Dloader.path=/app/drivers -cp /app/app.jar org.springframework.boot.loader.launch.PropertiesLauncher "$@"
fi

if [ "${MODE}" == "baked" ] && [ -f "${ARCHIVE_FILE}" ]; then
  echo "[Entrypoint] Booting with baked AppCDS archive: ${ARCHIVE_FILE}"
  JVM_FLAGS+=("-XX:SharedArchiveFile=${ARCHIVE_FILE}" "-Xshare:auto")
else
  echo "[Entrypoint] Booting without AppCDS archive (APPCDS_MODE=${MODE})"
fi

exec java "${JVM_FLAGS[@]}" -jar /app/app.jar "$@"
