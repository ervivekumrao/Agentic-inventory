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
Cold-Start Benchmark Statistical Summary Generator
Reads build/coldstart/run_results.csv, calculates statistical medians, p95s, and noise floor,
and generates docs/perf/coldstart-baseline.md.
"""

import csv
import math
import os
import sys

CSV_PATH = "build/coldstart/run_results.csv"
REPORT_PATH = "docs/perf/coldstart-baseline.md"

def calculate_stats(values):
    if not values:
        return 0.0, 0.0, 0.0
    sorted_vals = sorted(values)
    n = len(sorted_vals)

    # Median
    if n % 2 == 1:
        median = sorted_vals[n // 2]
    else:
        median = (sorted_vals[n // 2 - 1] + sorted_vals[n // 2]) / 2.0

    # p95
    p95_idx = max(0, int(math.ceil(0.95 * n)) - 1)
    p95 = sorted_vals[p95_idx]

    # Noise floor (spread = max - min)
    spread = sorted_vals[-1] - sorted_vals[0]
    return median, p95, spread

def main():
    if not os.path.exists(CSV_PATH):
        print(f"Error: CSV results file not found at {CSV_PATH}")
        sys.exit(1)

    runs_by_variant = {}
    with open(CSV_PATH, "r", encoding="utf-8") as f:
        reader = csv.DictReader(f)
        for row in reader:
            variant = row.get("variant", "baseline")
            if variant not in runs_by_variant:
                runs_by_variant[variant] = []
            runs_by_variant[variant].append({
                "jvm_start_sec": float(row.get("jvm_start_sec", 0)),
                "time_to_ready_sec": float(row.get("time_to_ready_sec", 0)),
                "time_to_first_res_sec": float(row.get("time_to_first_res_sec", 0)),
                "p50_latency_ms": float(row.get("p50_latency_ms", 0)),
                "p95_latency_ms": float(row.get("p95_latency_ms", 0)),
                "p99_latency_ms": float(row.get("p99_latency_ms", 0)),
                "classes_loaded": float(row.get("classes_loaded", 0)),
                "rss_mb": float(row.get("rss_mb", 0)),
            })

    os.makedirs(os.path.dirname(REPORT_PATH), exist_ok=True)

    lines = [
        "# Cold-Start Baseline Performance Summary",
        "",
        "Automated benchmark statistical summary generated from `scripts/coldstart_bench.sh` runs.",
        "",
        "| Variant | Metric | Median | p95 | Noise Floor (Spread) |",
        "| :--- | :--- | :--- | :--- | :--- |"
    ]

    for variant, runs in runs_by_variant.items():
        jvm_m, jvm_p95, jvm_sp = calculate_stats([r["jvm_start_sec"] for r in runs])
        ready_m, ready_p95, ready_sp = calculate_stats([r["time_to_ready_sec"] for r in runs])
        first_m, first_p95, first_sp = calculate_stats([r["time_to_first_res_sec"] for r in runs])
        p50_m, p50_p95, p50_sp = calculate_stats([r["p50_latency_ms"] for r in runs])
        p95_m, p95_p95, p95_sp = calculate_stats([r["p95_latency_ms"] for r in runs])
        p99_m, p99_p95, p99_sp = calculate_stats([r["p99_latency_ms"] for r in runs])
        cls_m, cls_p95, cls_sp = calculate_stats([r["classes_loaded"] for r in runs])
        rss_m, rss_p95, rss_sp = calculate_stats([r["rss_mb"] for r in runs])

        lines.append(f"| `{variant}` | JVM Startup (s) | {jvm_m:.3f} | {jvm_p95:.3f} | ±{jvm_sp:.3f} |")
        lines.append(f"| `{variant}` | Time to Ready UP (s) | {ready_m:.3f} | {ready_p95:.3f} | ±{ready_sp:.3f} |")
        lines.append(f"| `{variant}` | Time to First Reservation (s) | {first_m:.3f} | {first_p95:.3f} | ±{first_sp:.3f} |")
        lines.append(f"| `{variant}` | Request p50 Latency (ms) | {p50_m:.2f} | {p50_p95:.2f} | ±{p50_sp:.2f} |")
        lines.append(f"| `{variant}` | Request p95 Latency (ms) | {p95_m:.2f} | {p95_p95:.2f} | ±{p95_sp:.2f} |")
        lines.append(f"| `{variant}` | Request p99 Latency (ms) | {p99_m:.2f} | {p99_p95:.2f} | ±{p99_sp:.2f} |")
        lines.append(f"| `{variant}` | Loaded Classes | {int(cls_m)} | {int(cls_p95)} | ±{int(cls_sp)} |")
        lines.append(f"| `{variant}` | Memory RSS (MB) | {rss_m:.1f} | {rss_p95:.1f} | ±{rss_sp:.1f} |")

    with open(REPORT_PATH, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")

    print(f"✅ Cold-start summary report generated at {REPORT_PATH}")

if __name__ == "__main__":
    main()
