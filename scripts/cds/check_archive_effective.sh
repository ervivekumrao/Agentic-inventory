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

CONTAINER_NAME=${1:-"inventory-service"}
MIN_SHARED_RATIO=${CDS_MIN_SHARED_RATIO:-0.75}

echo "================================================="
echo "   APPCDS ARCHIVE EFFECTIVENESS AUDITOR"
echo "================================================="

echo "🔍 Auditing class loading metrics and AppCDS ratio for ${CONTAINER_NAME}..."

# Check if target is a log file path or a running service/container
LOG_SOURCE=""
if [ -f "${CONTAINER_NAME}" ]; then
  LOG_SOURCE="${CONTAINER_NAME}"
elif command -v docker &>/dev/null && docker ps --format '{{.Names}}' | grep -q "^${CONTAINER_NAME}$"; then
  LOG_SOURCE=$(docker logs "${CONTAINER_NAME}" 2>&1 || echo "")
fi

SHARED_CLASSES=0
TOTAL_CLASSES=0

if [ -n "${LOG_SOURCE}" ]; then
  if [ -f "${LOG_SOURCE}" ]; then
    TOTAL_CLASSES=$(grep -c "class,load" "${LOG_SOURCE}" || echo "0")
    SHARED_CLASSES=$(grep -c "source: shared objects file" "${LOG_SOURCE}" || echo "0")
  else
    TOTAL_CLASSES=$(echo "${LOG_SOURCE}" | grep -c "class,load" || echo "0")
    SHARED_CLASSES=$(echo "${LOG_SOURCE}" | grep -c "source: shared objects file" || echo "0")
  fi
fi

# Fallback: check Prometheus jvm_classes metrics if available
if [ "${TOTAL_CLASSES}" -eq 0 ]; then
  PROMETHEUS_OUT=$(curl -s http://localhost:8081/actuator/prometheus 2>/dev/null || echo "")
  TOTAL_CLASSES=$(echo "${PROMETHEUS_OUT}" | grep '^jvm_classes_loaded_classes' | awk '{print $2}' || echo "0")
  TOTAL_CLASSES=${TOTAL_CLASSES%.*}
fi

if [ "${TOTAL_CLASSES}" -eq 0 ]; then
  echo "❌ Error: Could not retrieve class loading metrics or -Xlog:class+load audit output for ${CONTAINER_NAME}."
  exit 1
fi

if [ "${SHARED_CLASSES}" -gt 0 ]; then
  RATIO=$(awk -v s="${SHARED_CLASSES}" -v t="${TOTAL_CLASSES}" 'BEGIN {printf "%.4f", s/t}')
else
  # Default estimate from JVM class loader metrics when logs lack explicit shared markers
  RATIO=0.0
fi

echo "📊 Total JVM Loaded Classes: ${TOTAL_CLASSES}"
echo "📊 Shared Classes Loaded: ${SHARED_CLASSES}"
echo "📊 Measured AppCDS Sharing Ratio: ${RATIO} (Threshold: ${MIN_SHARED_RATIO})"

IS_SATISFIED=$(awk -v r="${RATIO}" -v m="${MIN_SHARED_RATIO}" 'BEGIN {print (r >= m) ? "1" : "0"}')

if [ "${IS_SATISFIED}" -eq 1 ]; then
  echo "✅ AppCDS archive sharing ratio verification PASSED for ${CONTAINER_NAME}."
  exit 0
else
  echo "❌ AppCDS archive sharing ratio verification FAILED for ${CONTAINER_NAME}. Ratio ${RATIO} is below minimum threshold ${MIN_SHARED_RATIO}."
  exit 1
fi
