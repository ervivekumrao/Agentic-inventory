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
import com.smartinventory.inventory.db.DbCapabilityProbe;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.actuate.health.Health;
import org.springframework.boot.actuate.health.HealthIndicator;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/**
 * Readiness health indicator ensuring database capability probing and strict SKIP LOCKED
 * verification pass before Kubernetes routes live traffic to the pod (T5.6 / ADR 0027).
 */
@Component("capabilityProbe")
public class CapabilityReadinessHealthIndicator implements HealthIndicator {

    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;
    private final Environment environment;

    @Autowired
    public CapabilityReadinessHealthIndicator(
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties,
            @Autowired(required = false) Environment environment) {
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
        this.environment = environment;
    }

    public CapabilityReadinessHealthIndicator(
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties) {
        this(capabilityProbe, reservationProperties, null);
    }

    @Override
    public Health health() {
        try {
            DbCapabilities capabilities = capabilityProbe.probeCapabilities();
            if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))
                    && capabilities.maturity() == DbCapabilities.DbMaturity.TEST_ONLY) {
                return Health.down()
                        .withDetail("reason", "Test-only database is not permitted in prod profile")
                        .withDetail("product", capabilities.product())
                        .withDetail("version", capabilities.majorVersion() + "." + capabilities.minorVersion())
                        .withDetail("probeResult", capabilities.probeResult())
                        .build();
            }

            String effectiveStrategy = reservationProperties.resolveEffectiveStrategy(capabilities);
            return Health.up()
                    .withDetail("product", capabilities.product())
                    .withDetail("version", capabilities.majorVersion() + "." + capabilities.minorVersion())
                    .withDetail("maturity", capabilities.maturity().name())
                    .withDetail("probeResult", capabilities.probeResult())
                    .withDetail("effectiveStrategy", effectiveStrategy)
                    .build();
        } catch (Exception e) {
            return Health.down(e)
                    .withDetail("reason", "Database capability probe failed: " + e.getMessage())
                    .build();
        }
    }
}
