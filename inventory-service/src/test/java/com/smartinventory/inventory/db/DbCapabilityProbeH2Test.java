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

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.smartinventory.inventory.config.ReservationProperties;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class DbCapabilityProbeH2Test {

    @Autowired
    private DbCapabilityProbe capabilityProbe;

    @Autowired
    private ReservationProperties reservationProperties;

    @Test
    void h2Database_executesSkipLockedProbe_andResolvesUnitPool() {
        DbCapabilities caps = capabilityProbe.probeCapabilities();

        assertTrue(caps.supportsSkipLocked());
        assertEquals(DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED, caps.skipLockedSyntax());
        assertEquals(DbCapabilities.DbMaturity.TEST_ONLY, caps.maturity());
        assertEquals("executed", caps.probeResult());
        assertEquals("UNIT_POOL_SKIP_LOCKED", reservationProperties.resolveEffectiveStrategy(caps));

        Logger initializerLogger = (Logger) LoggerFactory.getLogger(DbCapabilityInitializer.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        initializerLogger.addAppender(appender);
        try {
            new DbCapabilityInitializer(capabilityProbe, reservationProperties).run();
            assertTrue(
                    appender.list.stream().anyMatch(e ->
                            e.getLevel() == Level.WARN
                                    && e.getFormattedMessage().contains("test-only embedded database")),
                    "Expected WARN log for H2 test-only database"
            );
        } finally {
            initializerLogger.detachAppender(appender);
        }
    }
}
