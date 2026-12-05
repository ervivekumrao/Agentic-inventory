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

package com.smartinventory.inventory.config;

import com.smartinventory.inventory.db.DbCapabilities;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

import java.util.ArrayList;
import java.util.List;

@Configuration
@ConfigurationProperties(prefix = "inventory.reservation")
public class ReservationProperties {

    private String strategy = "AUTO";
    private String probe = "execute";
    private List<String> hotSkus = new ArrayList<>();
    private int poolSize = 500;
    private int hotPoolSize = 1000;
    private int maxConcurrent = 20;
    private int perSkuMaxConcurrent = 10;

    public String getStrategy() {
        return strategy;
    }

    public void setStrategy(String strategy) {
        this.strategy = strategy;
    }

    public String getProbe() {
        return probe;
    }

    public void setProbe(String probe) {
        this.probe = probe;
    }

    public boolean isExecuteProbeEnabled() {
        String mode = (probe != null && !probe.isBlank()) ? probe.trim().toLowerCase() : "execute";
        if ("execute".equals(mode)) {
            return true;
        }
        if ("metadata".equals(mode)) {
            return false;
        }
        throw new IllegalArgumentException("Unknown inventory.reservation.probe mode: " + probe);
    }

    public List<String> getHotSkus() {
        return hotSkus;
    }

    public void setHotSkus(List<String> hotSkus) {
        this.hotSkus = hotSkus;
    }

    public int getPoolSize() {
        return poolSize;
    }

    public void setPoolSize(int poolSize) {
        this.poolSize = poolSize;
    }

    public int getHotPoolSize() {
        return hotPoolSize;
    }

    public void setHotPoolSize(int hotPoolSize) {
        this.hotPoolSize = hotPoolSize;
    }

    public int getMaxConcurrent() {
        return maxConcurrent;
    }

    public void setMaxConcurrent(int maxConcurrent) {
        this.maxConcurrent = maxConcurrent;
    }

    public int getPerSkuMaxConcurrent() {
        return perSkuMaxConcurrent;
    }

    public void setPerSkuMaxConcurrent(int perSkuMaxConcurrent) {
        this.perSkuMaxConcurrent = perSkuMaxConcurrent;
    }

    public String resolveEffectiveStrategy(DbCapabilities capabilities) {
        String configured = (strategy != null && !strategy.isBlank()) ? strategy.trim().toUpperCase() : "AUTO";

        if (!"AUTO".equals(configured) && !"UNIT_POOL_SKIP_LOCKED".equals(configured)) {
            throw new IllegalArgumentException(
                    "Unsupported reservation strategy '" + strategy + "'. Only 'AUTO' and 'UNIT_POOL_SKIP_LOCKED' " +
                    "are supported (strict SKIP LOCKED policy per ADR 0027; COUNTER fallback has been removed).");
        }

        if (capabilities != null && (!capabilities.supportsSkipLocked()
                || capabilities.maturity() == DbCapabilities.DbMaturity.UNSUPPORTED
                || "failed".equalsIgnoreCase(capabilities.probeResult())
                || "unsupported".equalsIgnoreCase(capabilities.probeResult()))) {
            String reasonDetail = (capabilities.failureReason() != null && !capabilities.failureReason().isBlank())
                    ? " Reason: " + capabilities.failureReason()
                    : " Upgrade to a supported database version (see docs/DATABASE_SUPPORT.md): "
                            + com.smartinventory.inventory.db.DbCapabilityProbe.SUPPORTED_ENGINES_SUMMARY + ".";
            throw new IllegalStateException(
                    "Database (" + capabilities.product() + " " + capabilities.majorVersion() + "." + capabilities.minorVersion()
                    + ", probe=" + capabilities.probeResult() + ") does not support strict SKIP LOCKED reservations."
                    + reasonDetail);
        }

        return "UNIT_POOL_SKIP_LOCKED";
    }
}
