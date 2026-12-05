/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.smartinventory.inventory.service;

import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.InventoryReservation;
import com.smartinventory.inventory.model.InventoryReservationUnit;
import com.smartinventory.inventory.repository.InventoryRepository;
import com.smartinventory.inventory.repository.InventoryReservationRepository;
import com.smartinventory.inventory.repository.InventoryReservationUnitRepository;
import com.smartinventory.inventory.repository.StockTransactionRepository;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

@Service
public class StockReconciliationService {

    private static final Logger log = LoggerFactory.getLogger(StockReconciliationService.class);

    public static final String METRIC_DRIFT_SKUS = "inventory.reconciliation.drift";
    public static final String METRIC_DRIFT_UNITS = "inventory.reconciliation.drift.units";

    private final InventoryRepository inventoryRepository;
    private final StockTransactionRepository transactionRepository;
    private final InventoryReservationRepository reservationRepository;
    private final InventoryReservationUnitRepository unitRepository;

    private final AtomicInteger driftedSkuCount = new AtomicInteger(0);
    private final AtomicLong totalDriftUnits = new AtomicLong(0L);
    private final AtomicReference<ReconciliationReport> lastReport = new AtomicReference<>();

    @Autowired
    public StockReconciliationService(
            InventoryRepository inventoryRepository,
            StockTransactionRepository transactionRepository,
            InventoryReservationRepository reservationRepository,
            InventoryReservationUnitRepository unitRepository,
            @Autowired(required = false) MeterRegistry meterRegistry) {
        this.inventoryRepository = inventoryRepository;
        this.transactionRepository = transactionRepository;
        this.reservationRepository = reservationRepository;
        this.unitRepository = unitRepository;

        if (meterRegistry != null) {
            Gauge.builder(METRIC_DRIFT_SKUS, driftedSkuCount, AtomicInteger::get)
                    .description("Number of SKUs exhibiting stock/ledger/reservation reconciliation drift")
                    .register(meterRegistry);
            Gauge.builder(METRIC_DRIFT_UNITS, totalDriftUnits, AtomicLong::get)
                    .description("Total absolute unit discrepancy across inventory, ledger, and reservation state")
                    .register(meterRegistry);
        }
    }

    @Scheduled(fixedDelayString = "${inventory.reconciliation.interval-ms:60000}")
    @SchedulerLock(name = "StockReconciliationService_reconcile", lockAtLeastFor = "10s", lockAtMostFor = "5m")
    @Transactional(readOnly = true)
    public void scheduledReconcile() {
        ReconciliationReport report = reconcileAll();
        if (report.driftedSkus() > 0) {
            log.warn("Stock reconciliation detected drift across {} SKUs ({} total drift units)",
                    report.driftedSkus(), report.totalDriftUnits());
        } else {
            log.debug("Stock reconciliation completed cleanly across {} SKUs with zero drift", report.totalSkusChecked());
        }
    }

    @Transactional(readOnly = true)
    public ReconciliationReport reconcileAll() {
        Map<String, InventoryItem> itemsBySku = new HashMap<>();
        for (InventoryItem item : inventoryRepository.findAll()) {
            itemsBySku.put(item.getSku(), item);
        }

        Map<String, LedgerTotals> ledgerBySku = new HashMap<>();
        for (Object[] row : transactionRepository.summarizeLedgerBySku()) {
            String sku = (String) row[0];
            long sum = ((Number) row[1]).longValue();
            long count = ((Number) row[2]).longValue();
            ledgerBySku.put(sku, new LedgerTotals(sum, count));
        }

        Map<String, Long> pendingUnitPoolBySku = new HashMap<>();
        // Legacy read-only COUNTER check retained for historical audit visibility (ADR 0027 / R4-6).
        Map<String, Long> pendingCounterBySku = new HashMap<>();
        for (Object[] row : reservationRepository.sumQuantityBySkuAndStrategyForStatus(InventoryReservation.STATUS_PENDING_PAYMENT)) {
            String sku = (String) row[0];
            String strategy = (String) row[1];
            long qty = ((Number) row[2]).longValue();
            if ("COUNTER".equals(strategy)) {
                pendingCounterBySku.merge(sku, qty, Long::sum);
            } else {
                pendingUnitPoolBySku.merge(sku, qty, Long::sum);
            }
        }

        Map<String, Map<String, Long>> unitCountsBySku = new HashMap<>();
        for (Object[] row : unitRepository.countAllUnitsBySkuAndStatus()) {
            String sku = (String) row[0];
            String status = (String) row[1];
            long count = ((Number) row[2]).longValue();
            unitCountsBySku.computeIfAbsent(sku, k -> new HashMap<>()).put(status, count);
        }

        TreeSet<String> allSkus = new TreeSet<>();
        allSkus.addAll(itemsBySku.keySet());
        allSkus.addAll(pendingUnitPoolBySku.keySet());
        allSkus.addAll(pendingCounterBySku.keySet());
        allSkus.addAll(unitCountsBySku.keySet());

        List<SkuDriftDetail> drifts = new ArrayList<>();
        long totalDrift = 0L;

        for (String sku : allSkus) {
            InventoryItem item = itemsBySku.get(sku);
            LedgerTotals ledger = ledgerBySku.get(sku);
            Map<String, Long> unitCounts = unitCountsBySku.getOrDefault(sku, Map.of());

            long poolAvailable = unitCounts.getOrDefault(InventoryReservationUnit.STATUS_AVAILABLE, 0L);
            long poolReserved = unitCounts.getOrDefault(InventoryReservationUnit.STATUS_RESERVED, 0L);
            long unitPoolHeaderQty = pendingUnitPoolBySku.getOrDefault(sku, 0L);
            long counterHeaderQty = pendingCounterBySku.getOrDefault(sku, 0L);

            List<String> issues = new ArrayList<>();
            long skuDriftUnits = 0L;

            if (item == null) {
                long orphanQty = poolAvailable + poolReserved + unitPoolHeaderQty + counterHeaderQty;
                if (orphanQty > 0) {
                    issues.add("Orphan reservation/pool state exists without master inventory item");
                    skuDriftUnits += orphanQty;
                }
                if (!issues.isEmpty()) {
                    drifts.add(new SkuDriftDetail(
                            sku, 0L, 0L, ledger != null ? ledger.sum() : null,
                            poolAvailable, poolReserved, unitPoolHeaderQty, counterHeaderQty, issues
                    ));
                    totalDrift += skuDriftUnits;
                }
                continue;
            }

            long onHandQuantity = item.getQuantity() != null ? item.getQuantity() : 0L;
            long counterReserved = item.getReservedQuantity() != null ? item.getReservedQuantity() : 0L;
            long physicalStock = onHandQuantity + counterReserved;

            if (ledger != null && ledger.txCount() > 0 && physicalStock != ledger.sum()) {
                long diff = Math.abs(physicalStock - ledger.sum());
                issues.add("Physical stock (" + physicalStock + ") does not match stock_transactions ledger sum (" + ledger.sum() + ")");
                skuDriftUnits += diff;
            }

            if (poolReserved != unitPoolHeaderQty) {
                long diff = Math.abs(poolReserved - unitPoolHeaderQty);
                issues.add("Unit-pool RESERVED count (" + poolReserved + ") does not match active PENDING_PAYMENT header total (" + unitPoolHeaderQty + ")");
                skuDriftUnits += diff;
            }

            if (counterReserved != counterHeaderQty) {
                long diff = Math.abs(counterReserved - counterHeaderQty);
                issues.add("Master reserved_quantity (" + counterReserved + ") does not match active COUNTER header total (" + counterHeaderQty + ")");
                skuDriftUnits += diff;
            }

            if (poolReserved > onHandQuantity) {
                long diff = poolReserved - onHandQuantity;
                issues.add("Unit-pool RESERVED units (" + poolReserved + ") exceed master on-hand quantity (" + onHandQuantity + ")");
                skuDriftUnits += diff;
            } else if ((poolAvailable + poolReserved) > onHandQuantity) {
                long diff = (poolAvailable + poolReserved) - onHandQuantity;
                issues.add("Total active unit pool (" + (poolAvailable + poolReserved) + ") exceeds master on-hand quantity (" + onHandQuantity + ")");
                skuDriftUnits += diff;
            }

            if (!issues.isEmpty()) {
                drifts.add(new SkuDriftDetail(
                        sku,
                        onHandQuantity,
                        counterReserved,
                        ledger != null && ledger.txCount() > 0 ? ledger.sum() : null,
                        poolAvailable,
                        poolReserved,
                        unitPoolHeaderQty,
                        counterHeaderQty,
                        issues
                ));
                totalDrift += skuDriftUnits;
            }
        }

        driftedSkuCount.set(drifts.size());
        totalDriftUnits.set(totalDrift);

        ReconciliationReport report = new ReconciliationReport(
                Instant.now(),
                allSkus.size(),
                drifts.size(),
                totalDrift,
                drifts.isEmpty() ? "HEALTHY" : "DRIFT_DETECTED",
                List.copyOf(drifts)
        );
        lastReport.set(report);
        return report;
    }

    public int getDriftedSkuCount() {
        return driftedSkuCount.get();
    }

    public long getTotalDriftUnits() {
        return totalDriftUnits.get();
    }

    public ReconciliationReport getLastReport() {
        return lastReport.get();
    }

    private record LedgerTotals(long sum, long txCount) {}

    public record SkuDriftDetail(
            String sku,
            long onHandQuantity,
            long counterReservedQuantity,
            Long ledgerQuantity,
            long unitPoolAvailable,
            long unitPoolReserved,
            long activeUnitPoolHeaderQuantity,
            long activeCounterHeaderQuantity,
            List<String> issues
    ) {}

    public record ReconciliationReport(
            Instant checkedAt,
            int totalSkusChecked,
            int driftedSkus,
            long totalDriftUnits,
            String status,
            List<SkuDriftDetail> drifts
    ) {}
}
