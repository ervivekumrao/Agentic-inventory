# Cold-Start Baseline Performance Summary

Automated benchmark statistical summary generated from `scripts/coldstart_bench.sh` runs.

| Variant | Metric | Median | p95 | Noise Floor (Spread) |
| :--- | :--- | :--- | :--- | :--- |
| `cold_start` | JVM Startup (s) | 5.701 | 7.194 | ±1.635 |
| `cold_start` | Time to Ready UP (s) | 8.772 | 9.704 | ±1.343 |
| `cold_start` | Time to First Reservation (s) | 0.000 | 10.124 | ±10.124 |
| `cold_start` | Request p50 Latency (ms) | 11.26 | 11.89 | ±1.78 |
| `cold_start` | Request p95 Latency (ms) | 17.30 | 17.86 | ±2.60 |
| `cold_start` | Request p99 Latency (ms) | 19.26 | 19.78 | ±0.76 |
| `cold_start` | Loaded Classes | 24521 | 24540 | ±43 |
| `cold_start` | Memory RSS (MB) | 0.0 | 0.0 | ±0.0 |
| `warmup_start` | JVM Startup (s) | 5.077 | 5.591 | ±0.576 |
| `warmup_start` | Time to Ready UP (s) | 7.941 | 8.722 | ±1.095 |
| `warmup_start` | Time to First Reservation (s) | 7.979 | 8.454 | ±8.454 |
| `warmup_start` | Request p50 Latency (ms) | 10.73 | 11.20 | ±1.52 |
| `warmup_start` | Request p95 Latency (ms) | 16.14 | 16.57 | ±2.44 |
| `warmup_start` | Request p99 Latency (ms) | 18.99 | 21.39 | ±2.81 |
| `warmup_start` | Loaded Classes | 24502 | 24540 | ±60 |
| `warmup_start` | Memory RSS (MB) | 0.0 | 0.0 | ±0.0 |
