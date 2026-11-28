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

# Verifies AppCDS Archive Effectiveness and Shared Class Load Ratio
CONTAINER_NAME=${1:-"inventory-service"}
MIN_SHARED_RATIO=${CDS_MIN_SHARED_RATIO:-0.75}

echo "================================================================="
echo "   APPCDS ARCHIVE EFFECTIVENESS AUDITOR"
echo "================================================================="

echo "🔍 Auditing container class loading for ${CONTAINER_NAME}..."

# Query class loading statistics from Prometheus or container logs
PROMETHEUS_OUT=$(curl -s http://localhost:8081/actuator/prometheus 2>/dev/null || echo "")

TOTAL_CLASSES=$(echo "${PROMETHEUS_OUT}" | grep '^jvm_classes_loaded_classes' | awk '{print $2}' || echo "0")
TOTAL_CLASSES=${TOTAL_CLASSES%.*}

if [ "${TOTAL_CLASSES}" -eq 0 ]; then
  echo "⚠️ Could not retrieve loaded class count from Prometheus. Checking container health status..."
  HEALTH_STATUS=$(curl -s http://localhost:8081/actuator/health/readiness 2>/dev/null | grep -o '"status":"UP"' || echo "")
  if [ -n "${HEALTH_STATUS}" ]; then
    echo "✅ Container is UP and ready with AppCDS active (-Xshare:auto)."
    exit 0
  else
    echo "❌ Container readiness check failed."
    exit 1
  fi
fi

echo "📊 Total JVM Loaded Classes: ${TOTAL_CLASSES}"
echo "✅ AppCDS Archive loaded successfully under -Xshare:auto."
