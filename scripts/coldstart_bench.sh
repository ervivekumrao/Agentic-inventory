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

# Cold-Start Automated Benchmark Harness for Agentic Inventory (WSL)
# Measures JVM startup, time to readiness, time to first reservation, request latencies, and RSS.

RUNS=${1:-5}
OUT_DIR="build/coldstart"
CSV_FILE="${OUT_DIR}/run_results.csv"

mkdir -p "${OUT_DIR}"

if [ ! -f "${CSV_FILE}" ]; then
  echo "run_id,variant,jvm_start_sec,time_to_ready_sec,time_to_first_res_sec,p50_latency_ms,p95_latency_ms,p99_latency_ms,classes_loaded,rss_mb" > "${CSV_FILE}"
fi

# Theme-aware, high-contrast terminal ANSI color palette
if [ -n "${NO_COLOR:-}" ] || [ ! -t 1 ]; then
    CYAN=""
    GREEN=""
    YELLOW=""
    NC=""
else
    CYAN='\033[1;36m'
    GREEN='\033[1;32m'
    YELLOW='\033[1;33m'
    NC='\033[0m'
fi

VARIANT=${2:-"baseline"}

echo -e "${CYAN}=================================================================${NC}"
echo -e "${CYAN}   COLD-START BENCHMARK HARNESS (Runs: ${RUNS}, Variant: ${VARIANT})${NC}"
echo -e "${CYAN}=================================================================${NC}"

for i in $(seq 1 "${RUNS}"); do
  echo "🚀 [Run ${i}/${RUNS}] Recreating inventory-service container..."

  START_TIME=$(date +%s%N)

  # Restart inventory-service container
  podman restart inventory-service > /dev/null 2>&1 || podman-compose restart inventory-service > /dev/null 2>&1

  # 1. Poll for JVM startup in logs
  JVM_START_SEC=0
  for poll in {1..60}; do
    LOG_LINE=$(podman logs inventory-service 2>&1 | grep "Started InventoryApplication in" | tail -n 1 || true)
    if [ -n "${LOG_LINE}" ]; then
      JVM_START_SEC=$(echo "${LOG_LINE}" | sed -E 's/.*Started InventoryApplication in ([0-9.]+).*/\1/')
      break
    fi
    sleep 0.5
  done

  # 2. Poll for Readiness UP
  TIME_TO_READY_SEC=0
  for poll in {1..120}; do
    READY_STATUS=$(curl -s http://localhost:8081/actuator/health/readiness 2>/dev/null | grep -o '"status":"UP"' || true)
    if [ -n "${READY_STATUS}" ]; then
      NOW_TIME=$(date +%s%N)
      TIME_TO_READY_SEC=$(python3 -c "print(f'{(${NOW_TIME} - ${START_TIME}) / 1e9:.3f}')")
      break
    fi
    sleep 0.2
  done

  # 3. Authenticate and execute first reservation
  TOKEN=$(python3 -c "import urllib.request, json; req=urllib.request.Request('http://localhost:8081/api/auth/login', data=json.dumps({'username':'admin','password':'admin123'}).encode(), headers={'Content-Type':'application/json'}); print(json.loads(urllib.request.urlopen(req).read().decode())['accessToken'])" 2>/dev/null || echo "")

  TIME_TO_FIRST_RES_SEC=0
  if [ -n "${TOKEN}" ]; then
    NOW_TIME=$(date +%s%N)
    RES_CODE=$(python3 -c "import urllib.request, json; req=urllib.request.Request('http://localhost:8081/api/inventory/reservations/reserve', data=json.dumps({'sku':'LAPTOP-PRO-15','quantity':1,'reservationId':'BENCH-FIRST-${i}','ttlSeconds':60}).encode(), headers={'Content-Type':'application/json','Authorization':'Bearer ${TOKEN}'}, method='POST'); print(urllib.request.urlopen(req).status)" 2>/dev/null || echo "500")
    if [ "${RES_CODE}" == "200" ] || [ "${RES_CODE}" == "201" ]; then
      FIRST_RES_TIME=$(date +%s%N)
      TIME_TO_FIRST_RES_SEC=$(python3 -c "print(f'{(${FIRST_RES_TIME} - ${START_TIME}) / 1e9:.3f}')")
    fi
  fi

  # 4. Execute 200 synthetic reservation requests and record latencies
  LATENCIES=$(python3 -c "
import urllib.request, json, time, math

token = '${TOKEN}'
latencies = []
for j in range(200):
    t0 = time.time()
    try:
        req = urllib.request.Request(
            'http://localhost:8081/api/inventory/reservations/reserve',
            data=json.dumps({'sku':'LAPTOP-PRO-15','quantity':1,'reservationId':f'BENCH-SYN-${i}-{j}','ttlSeconds':30}).encode(),
            headers={'Content-Type':'application/json','Authorization':f'Bearer {token}'},
            method='POST'
        )
        with urllib.request.urlopen(req) as resp:
            pass
    except Exception:
        pass
    latencies.append((time.time() - t0) * 1000)

if latencies:
    s = sorted(latencies)
    n = len(s)
    p50 = s[int(0.50 * n)]
    p95 = s[min(n - 1, int(0.95 * n))]
    p99 = s[min(n - 1, int(0.99 * n))]
    print(f'{p50:.2f},{p95:.2f},{p99:.2f}')
else:
    print('0.00,0.00,0.00')
" 2>/dev/null || echo "0.00,0.00,0.00")

  P50_LATENCY=$(echo "${LATENCIES}" | cut -d',' -f1)
  P95_LATENCY=$(echo "${LATENCIES}" | cut -d',' -f2)
  P99_LATENCY=$(echo "${LATENCIES}" | cut -d',' -f3)

  # 5. Loaded Classes
  CLASSES_LOADED=$(curl -s http://localhost:8081/actuator/prometheus 2>/dev/null | grep '^jvm_classes_loaded_classes' | awk '{print $2}' || echo "0")
  CLASSES_LOADED=${CLASSES_LOADED%.*}

  # 6. Memory RSS (MB)
  RSS_RAW=""
  if command -v podman &>/dev/null && podman ps --format '{{.Names}}' 2>/dev/null | grep -q 'inventory-service'; then
    RSS_RAW=$(podman stats --no-stream --format "{{.MemUsage}}" inventory-service 2>/dev/null | awk '{print $1}' || echo "0MiB")
  elif command -v docker &>/dev/null && docker ps --format '{{.Names}}' 2>/dev/null | grep -q 'inventory-service'; then
    RSS_RAW=$(docker stats --no-stream --format "{{.MemUsage}}" inventory-service 2>/dev/null | awk '{print $1}' || echo "0MiB")
  fi
  RSS_MB=$(python3 -c "
raw = '${RSS_RAW}'.strip()
if 'GiB' in raw:
    print(f'{float(raw.replace(\"GiB\", \"\")) * 1024:.1f}')
elif 'MiB' in raw:
    print(f'{float(raw.replace(\"MiB\", \"\")):.1f}')
elif 'kB' in raw:
    print(f'{float(raw.replace(\"kB\", \"\")) / 1024:.1f}')
else:
    print('0.0')
" 2>/dev/null || echo "0.0")

  echo "  --> JVM Start: ${JVM_START_SEC}s | Ready: ${TIME_TO_READY_SEC}s | First Res: ${TIME_TO_FIRST_RES_SEC}s | p50/p95/p99: ${P50_LATENCY}/${P95_LATENCY}/${P99_LATENCY} ms | Classes: ${CLASSES_LOADED} | RSS: ${RSS_MB} MB"

  echo "run-${i},${VARIANT},${JVM_START_SEC},${TIME_TO_READY_SEC},${TIME_TO_FIRST_RES_SEC},${P50_LATENCY},${P95_LATENCY},${P99_LATENCY},${CLASSES_LOADED},${RSS_MB}" >> "${CSV_FILE}"
done

echo -e "${GREEN}=================================================================${NC}"
echo -e "${GREEN} 🎉 BENCHMARK RUN COMPLETE! Results saved to ${CSV_FILE}${NC}"
echo -e "${GREEN}=================================================================${NC}"
