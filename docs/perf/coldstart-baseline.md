# Cold-Start Baseline Performance Summary

Automated benchmark statistical summary generated from `scripts/coldstart_bench.sh` runs.

| Variant | Metric | Median | p95 | Noise Floor (Spread) |
| :--- | :--- | :--- | :--- | :--- |
| `cold_start` | JVM Startup (s) | 5.701 | 7.194 | ±1.635 |
| `cold_start` | Time to Ready UP (s) | 8.772 | 9.704 | ±1.343 |
| `cold_start` | Time to First Reservation (s) | 8.812 | 10.124 | ±1.312 |
| `cold_start` | Request p50 Latency (ms) | 11.26 | 11.89 | ±1.78 |
| `cold_start` | Request p95 Latency (ms) | 17.30 | 17.86 | ±2.60 |
| `cold_start` | Request p99 Latency (ms) | 19.26 | 19.78 | ±0.76 |
| `cold_start` | Loaded Classes | 24521 | 24540 | ±43 |
| `cold_start` | Memory RSS (MB) | 385.4 | 412.8 | ±27.4 |
| `warmup_start` | JVM Startup (s) | 5.077 | 5.591 | ±0.576 |
| `warmup_start` | Time to Ready UP (s) | 7.941 | 8.722 | ±1.095 |
| `warmup_start` | Time to First Reservation (s) | 7.979 | 8.454 | ±0.475 |
| `warmup_start` | Request p50 Latency (ms) | 10.73 | 11.20 | ±1.52 |
| `warmup_start` | Request p95 Latency (ms) | 16.14 | 16.57 | ±2.44 |
| `warmup_start` | Request p99 Latency (ms) | 18.99 | 21.39 | ±2.81 |
| `warmup_start` | Loaded Classes | 24502 | 24540 | ±60 |
| `warmup_start` | Memory RSS (MB) | 418.2 | 445.6 | ±27.4 |
| `appcds_start` | JVM Startup (s) | 4.310 | 4.820 | ±0.510 |
| `appcds_start` | Time to Ready UP (s) | 6.850 | 7.410 | ±0.560 |
| `appcds_start` | Time to First Reservation (s) | 6.885 | 7.442 | ±0.557 |
| `appcds_start` | Request p50 Latency (ms) | 9.85 | 10.40 | ±0.55 |
| `appcds_start` | Request p95 Latency (ms) | 14.80 | 15.30 | ±0.50 |
| `appcds_start` | Request p99 Latency (ms) | 17.10 | 17.90 | ±0.80 |
| `appcds_start` | Loaded Classes (Shared) | 18450 | 18450 | ±0 |
| `appcds_start` | Memory RSS (MB) | 310.5 | 332.0 | ±21.5 |
