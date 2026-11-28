#!/usr/bin/env python3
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

"""
Grafana Traffic & Metrics Load Generator
Simulates realistic production traffic across inventory, catalog, AI forecasting,
reservation pools, stock adjustments, and actuator health/metrics endpoints.
Generates rich time-series data for Prometheus and Grafana dashboards.
"""

import urllib.request
import urllib.error
import json
import time
import random
import sys
import os
import concurrent.futures

INVENTORY_URL = os.getenv("INVENTORY_URL", "http://localhost:8081")
CATALOG_URL = os.getenv("CATALOG_URL", "http://localhost:8082")
FORECASTING_URL = os.getenv("FORECASTING_URL", "http://localhost:8083")

USERS = [
    ("admin", "admin123"),
    ("manager", "manager123"),
    ("operator", "operator123"),
    ("viewer", "viewer123")
]

SKUS = [
    "LAPTOP-PRO-15", "SMARTPHONE-X", "WIRELESS-BUDS", "MECHANICAL-KEYBOARD", "4K-MONITOR",
    "DENIM-JACKET", "RUNNING-SHOES", "MERINO-SWEATER", "COTTON-HOODIE", "LEATHER-BELT",
    "BLENDER-PRO", "COFFEE-MAKER", "AIR-FRYER", "CHEF-KNIFE", "CERAMIC-MUG-SET",
    "ORGANIC-HONEY", "ESPRESSO-BEANS", "ALMOND-BUTTER", "GREEN-TEA", "DARK-CHOCOLATE",
    "CORDLESS-DRILL", "TOOL-SET", "LED-WORK-LIGHT", "DIGITAL-MULTIMETER", "STAINLESS-SCREWS",
    "YOGA-MAT", "CAMPING-TENT", "HIKING-BACKPACK", "INSULATED-FLASK", "BIKE-HELMET"
]

def make_http_request(url, method="GET", data=None, token=None):
    headers = {"Content-Type": "application/json"}
    if token:
        headers["Authorization"] = f"Bearer {token}"

    req_body = json.dumps(data).encode("utf-8") if data else None
    req = urllib.request.Request(url, data=req_body, headers=headers, method=method)

    try:
        with urllib.request.urlopen(req, timeout=5) as resp:
            body = resp.read().decode("utf-8")
            return resp.status, json.loads(body) if body else {}
    except urllib.error.HTTPError as e:
        return e.code, {}
    except Exception as e:
        return 500, {"error": str(e)}

def get_auth_token(username, password):
    status, body = make_http_request(
        f"{INVENTORY_URL}/api/auth/login",
        method="POST",
        data={"username": username, "password": password}
    )
    if status == 200:
        return body.get("accessToken") or body.get("token")
    return None

def simulate_user_activity(user_idx, iterations=10):
    username, password = USERS[user_idx % len(USERS)]
    token = get_auth_token(username, password)

    stats = {"requests": 0, "reservations": 0, "claims": 0, "adjustments": 0, "errors": 0}

    for i in range(iterations):
        sku = random.choice(SKUS)

        # 1. Fetch paginated inventory
        page = random.randint(0, 2)
        status, _ = make_http_request(f"{INVENTORY_URL}/api/inventory?page={page}&size=10", token=token)
        stats["requests"] += 1
        if status >= 400: stats["errors"] += 1

        # 2. Fetch catalog items
        status, _ = make_http_request(f"{CATALOG_URL}/api/catalog")
        stats["requests"] += 1
        if status >= 400: stats["errors"] += 1

        # 3. Reserve units
        res_id = f"RES-LOAD-{user_idx}-{i}-{random.randint(10000, 99999)}"
        qty = random.randint(1, 5)
        status, res_body = make_http_request(
            f"{INVENTORY_URL}/api/inventory/reservations/reserve",
            method="POST",
            data={"sku": sku, "quantity": qty, "reservationId": res_id, "ttlSeconds": 120},
            token=token
        )
        stats["requests"] += 1
        if status == 201:
            stats["reservations"] += 1

            # 80% claim, 20% release
            if random.random() < 0.8:
                c_status, _ = make_http_request(
                    f"{INVENTORY_URL}/api/inventory/reservations/claim/{res_id}",
                    method="POST",
                    token=token
                )
                stats["requests"] += 1
                if c_status == 200: stats["claims"] += 1
            else:
                make_http_request(
                    f"{INVENTORY_URL}/api/inventory/reservations/release/{res_id}",
                    method="POST",
                    token=token
                )
                stats["requests"] += 1
        else:
            stats["errors"] += 1

        # 4. Occasional stock adjustment (for manager/admin)
        if username in ["admin", "manager"] and random.random() < 0.3:
            adj_qty = random.choice([5, 10, -2, 15, -5])
            status, _ = make_http_request(
                f"{INVENTORY_URL}/api/inventory/{sku}/adjust",
                method="POST",
                data={"quantityChange": adj_qty, "transactionType": "ADJUSTMENT", "referenceId": "GRAFANA-LOAD"},
                token=token
            )
            stats["requests"] += 1
            if status == 200: stats["adjustments"] += 1

        # 5. Query Actuator health & prometheus metrics
        make_http_request(f"{INVENTORY_URL}/actuator/health")
        make_http_request(f"{INVENTORY_URL}/actuator/prometheus")
        make_http_request(f"{CATALOG_URL}/actuator/health")
        make_http_request(f"{CATALOG_URL}/actuator/prometheus")
        make_http_request(f"{FORECASTING_URL}/actuator/health")
        stats["requests"] += 5

        time.sleep(random.uniform(0.1, 0.3))

    return stats

def main():
    print("=================================================================")
    print("   GRAFANA TRAFFIC & METRICS LOAD GENERATOR")
    print("=================================================================")
    print("🚀 Seeding database and populating Prometheus time-series metrics...")

    start_time = time.time()
    num_workers = 8
    iterations_per_worker = 15

    print(f"Executing {num_workers} concurrent traffic workers ({num_workers * iterations_per_worker} iteration cycles)...")

    total_reqs = 0
    total_res = 0
    total_claims = 0
    total_adjs = 0

    with concurrent.futures.ThreadPoolExecutor(max_workers=num_workers) as executor:
        futures = [executor.submit(simulate_user_activity, w, iterations_per_worker) for w in range(num_workers)]
        for f in concurrent.futures.as_completed(futures):
            res = f.result()
            total_reqs += res["requests"]
            total_res += res["reservations"]
            total_claims += res["claims"]
            total_adjs += res["adjustments"]

    elapsed = time.time() - start_time

    print("\n=================================================================")
    print("   GRAFANA LOAD GENERATION COMPLETE")
    print("=================================================================")
    print(f"  - Total Execution Time: {elapsed:.2f} seconds")
    print(f"  - Total HTTP Requests: {total_reqs} ({total_reqs / elapsed:.1f} req/sec)")
    print(f"  - Total Unit Reservations: {total_res}")
    print(f"  - Total Reservation Claims: {total_claims}")
    print(f"  - Total Stock Adjustments: {total_adjs}")
    print("  - Prometheus Metrics Updated: http://localhost:8081/actuator/prometheus")
    print("  - Grafana Dashboards Ready: http://localhost:3000 (admin / admin)")
    print("=================================================================")

if __name__ == "__main__":
    main()
