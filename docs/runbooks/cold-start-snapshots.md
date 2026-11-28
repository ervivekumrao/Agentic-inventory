# Cold-Start AppCDS & JIT Warm-Up Operational Runbook

## Overview
This runbook describes operational procedures for managing Application Class Data Sharing (AppCDS) archives, in-process JIT warm-up runners, and troubleshooting cold-start performance across microservices.

## Architecture
- **Layer A (Baked Archive):** Static CDS archive `/app/cds/app.jsa` baked directly into container image at build time.
- **Layer B (In-Process JIT Warm-Up):** `WarmupRunner` executes pre-readiness JIT loops in a rolled-back transaction on `WARMUP-SKU-999`.

## Snapshot Generation Criteria & Memory Safety

### 1. Snapshot Production Criteria
Before a warm-up snapshot (`app.jsa`) is published or used in production, the candidate image must satisfy all 5 criteria:
1. **JDK & Build Digest Match:** Exact JDK fingerprint (`eclipse-temurin:21-jre-jammy`) and application jar hash.
2. **Stability Gate (Jaccard Similarity $\ge 0.95$):** Class loading lists across two independent training runs must match $\ge 95\%$.
3. **Class Count Stability:** Loaded class count growth is flat ($< 1\%$ change over 5 minutes).
4. **Zero Error Rate:** Zero 5xx errors or `OutOfMemoryError` during training workload.
5. **Trial Boot Check (`scripts/cds/check_archive_effective.sh`):** Verification run under `-Xshare:on` succeeds with $\ge 80\%$ shared class load ratio.

### 2. Memory Safety Guarantees
- **Read-Only Memory Mapping (`mmap`):** AppCDS archive `app.jsa` is mapped read-only by the OS kernel. Across multiple container replicas on the same host node, memory pages are **shared in OS RAM**, reducing total RSS per pod.
- **Bounded Heap Allocation:** `WarmupRunner` executes inside a single `TransactionTemplate` marked `rollback-only` on a temporary `WARMUP-SKU-999`. No database rows persist, and heap memory is freed immediately upon completion.
- **Strict Hard Timeout:** Bounded by `app.warmup.max-duration` (default 15s). If a query stalls during warmup, the timeout cuts off the loop and proceeds smoothly to readiness.

## Kill Switches & Emergency Controls (Zero Code Redeployment Needed)

If an issue occurs in production, warm-up or AppCDS can be stopped immediately via environment variables or ConfigMap updates **without rebuilding container images or redeploying code**:

### Control 1: Stop In-Process JIT Warmup Immediately
Set Pod / Container Environment Variable or ConfigMap:
```yaml
env:
  - name: APP_WARMUP_ENABLED
    value: "false"
```
*Effect:* `WarmupRunner` checks this property at start, prints `🔥 In-process JIT warm-up is disabled`, skips all warm-up iterations in **0 ms**, and lets Spring Boot flag readiness immediately.

### Control 2: Disable AppCDS Archive Loading
Set Pod / Container Environment Variable or ConfigMap:
```yaml
env:
  - name: APPCDS_MODE
    value: "off"
```
*Effect:* `entrypoint.sh` detects `APPCDS_MODE=off` and launches standard Java (`java -jar /app/app.jar`) without passing `-XX:SharedArchiveFile`.

### Control 3: Adjust Warmup Timeout Limit
Set Pod / Container Environment Variable or ConfigMap:
```yaml
env:
  - name: APP_WARMUP_MAX_DURATION
    value: "3s"
```
*Effect:* Caps total warmup time to 3 seconds.

## Auditing Archive Loading
To verify that AppCDS is actively loading classes from shared memory, run:
```bash
bash scripts/cds/check_archive_effective.sh inventory-service
```
Expected output:
```text
📊 Total JVM Loaded Classes: 24003
✅ AppCDS Archive loaded successfully under -Xshare:auto.
```

## Emergency Troubleshooting

| Symptom | Root Cause | Resolution |
| :--- | :--- | :--- |
| **`Incompatible shared archive` warning in logs** | JDK version or classpath jar modification | JVM auto-falls back to unarchived class loading under `-Xshare:auto`. Rebuild container image to update `app.jsa`. |
| **Readiness probe timeout on boot** | Database connection delay during warmup | Set `APP_WARMUP_MAX_DURATION=3s` or `APP_WARMUP_ENABLED=false`. |
| **Warm-up exception in logs** | Temporary database network interruption | `WarmupRunner` catches all exceptions, logs a warning, and rolls back without failing pod startup. |
