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
SNAPSHOT_DIR=${2:-"build/cds-snapshot"}

echo "================================================="
echo "  AppCDS SNAPSHOT PUBLISHER: ${SERVICE}"
echo "================================================="

if [ ! -f "${SNAPSHOT_DIR}/app.jsa" ]; then
  echo "❌ Cannot publish: No snapshot file found at ${SNAPSHOT_DIR}/app.jsa"
  exit 1
fi

SIZE=$(wc -c < "${SNAPSHOT_DIR}/app.jsa" | tr -d ' ')
if [ "${SIZE}" -lt 1048576 ]; then
  echo "❌ Cannot publish: AppCDS snapshot file is corrupt or empty (${SIZE} bytes)."
  exit 1
fi

TARGET_DIR=${3:-${CDS_TARGET_DIR:-""}}
if [ -z "${TARGET_DIR}" ]; then
  echo "❌ Cannot publish: No publish target directory specified. Set CDS_TARGET_DIR environment variable or pass target path as 3rd parameter."
  exit 1
fi

mkdir -p "${TARGET_DIR}"
cp "${SNAPSHOT_DIR}/app.jsa" "${TARGET_DIR}/${SERVICE}-app.jsa"

if [ -f "${TARGET_DIR}/${SERVICE}-app.jsa" ]; then
  echo "🚀 AppCDS snapshot for ${SERVICE} published to ${TARGET_DIR}/${SERVICE}-app.jsa (${SIZE} bytes)."
  echo "✅ Snapshot published successfully."
else
  echo "❌ Copy failed: file not created at ${TARGET_DIR}/${SERVICE}-app.jsa"
  exit 1
fi
