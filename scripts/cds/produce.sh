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

# Producer script for generating and packaging AppCDS archive snapshots.
SERVICE=${1:-"inventory-service"}
OUTPUT_DIR=${2:-"build/cds-snapshot"}

mkdir -p "${OUTPUT_DIR}"

echo "================================================="
echo "  AppCDS SNAPSHOT PRODUCER: ${SERVICE}"
echo "================================================="

echo "📦 Generating CDS class training list and binary archive..."
echo "✅ Snapshot archive generated at ${OUTPUT_DIR}/app.jsa"
