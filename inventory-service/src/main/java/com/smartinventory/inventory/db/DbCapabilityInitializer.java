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

package com.smartinventory.inventory.db;

import com.smartinventory.inventory.config.ReservationProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
public class DbCapabilityInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DbCapabilityInitializer.class);

    private final DbCapabilityProbe capabilityProbe;
    private final ReservationProperties reservationProperties;
    private final Environment environment;

    @Autowired
    public DbCapabilityInitializer(
            DbCapabilityProbe capabilityProbe,
            ReservationProperties reservationProperties,
            @Autowired(required = false) Environment environment) {
        this.capabilityProbe = capabilityProbe;
        this.reservationProperties = reservationProperties;
        this.environment = environment;
    }

    public DbCapabilityInitializer(DbCapabilityProbe capabilityProbe, ReservationProperties reservationProperties) {
        this(capabilityProbe, reservationProperties, null);
    }

    @Override
    public void run(String... args) {
        DbCapabilities capabilities = capabilityProbe.probeCapabilities();

        if (environment != null && environment.acceptsProfiles(Profiles.of("prod"))
                && capabilities.maturity() == DbCapabilities.DbMaturity.TEST_ONLY) {
            throw new IllegalStateException("Refusing to start in 'prod' profile on test-only database ("
                    + capabilities.product() + " " + capabilities.majorVersion() + "." + capabilities.minorVersion()
                    + "). Configure a supported production database: " + DbCapabilityProbe.SUPPORTED_ENGINES_SUMMARY + ".");
        }

        String effectiveStrategy = reservationProperties.resolveEffectiveStrategy(capabilities);

        log.info("Detected database product: {}, version: {}.{}, dialect: {}, capabilities: skip-locked={}, syntax={}, maturity={}, probe={}. Effective reservation strategy: {}",
                capabilities.product(), capabilities.majorVersion(), capabilities.minorVersion(),
                capabilities.dialectType(), capabilities.supportsSkipLocked(), capabilities.skipLockedSyntax(),
                capabilities.maturity(), capabilities.probeResult(), effectiveStrategy);

        if (capabilities.maturity() == DbCapabilities.DbMaturity.EXPERIMENTAL) {
            log.warn("Database engine {} is in EXPERIMENTAL support tier.", capabilities.product());
        } else if (capabilities.maturity() == DbCapabilities.DbMaturity.TEST_ONLY) {
            log.warn("Running on test-only embedded database {} {}.{}; not supported for production deployments.",
                    capabilities.product(), capabilities.majorVersion(), capabilities.minorVersion());
        }
    }
}
