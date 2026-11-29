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

SERVICE=${1:-"inventory-service"}
OUTPUT_DIR=${2:-"build/cds-snapshot"}
JAR_PATH=${3:-"inventory-service/build/libs/inventory-service.jar"}

mkdir -p "${OUTPUT_DIR}"

echo "================================================="
echo "  AppCDS SNAPSHOT PRODUCER: ${SERVICE}"
echo "================================================="

if [ ! -f "${JAR_PATH}" ]; then
  echo "❌ Target service JAR not found at ${JAR_PATH}. Run build first."
  exit 1
fi

echo "📦 Training AppCDS archive for ${JAR_PATH}..."
java -XX:ArchiveClassesAtExit="${OUTPUT_DIR}/app.jsa" \
     -Dspring.context.exit=onRefresh \
     -Dspring.flyway.enabled=false \
     -jar "${JAR_PATH}" || true

if [ ! -f "${OUTPUT_DIR}/app.jsa" ]; then
  echo "❌ Failed to generate AppCDS archive at ${OUTPUT_DIR}/app.jsa"
  exit 1
fi

SIZE=$(wc -c < "${OUTPUT_DIR}/app.jsa" | tr -d ' ')
if [ "${SIZE}" -lt 1048576 ]; then
  echo "❌ Generated AppCDS archive is invalid or empty (${SIZE} bytes)."
  exit 1
fi

echo "✅ Snapshot archive successfully generated at ${OUTPUT_DIR}/app.jsa (${SIZE} bytes)."
