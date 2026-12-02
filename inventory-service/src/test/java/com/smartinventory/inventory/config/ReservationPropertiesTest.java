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
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ReservationPropertiesTest {

    @Test
    @DisplayName("AUTO strategy selects UNIT_POOL_SKIP_LOCKED when database supports skip-locked")
    void testAutoStrategySelectsUnitPool() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("AUTO");

        DbCapabilities postgres = new DbCapabilities("PostgreSQL", 16, 0, true, DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED, DbCapabilities.DbMaturity.CERTIFIED);
        String effective = props.resolveEffectiveStrategy(postgres);

        assertEquals("UNIT_POOL_SKIP_LOCKED", effective);
    }

    @Test
    @DisplayName("AUTO strategy selects COUNTER when database lacks skip-locked support")
    void testAutoStrategySelectsCounter() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("AUTO");

        DbCapabilities mysql57 = new DbCapabilities("MySQL", 5, 7, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.BASIC);
        String effective = props.resolveEffectiveStrategy(mysql57);

        assertEquals("COUNTER", effective);
    }

    @Test
    @DisplayName("Explicit UNIT_POOL_SKIP_LOCKED fails startup if database lacks skip-locked support")
    void testExplicitUnitPoolFailsIfUnsupported() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("UNIT_POOL_SKIP_LOCKED");

        DbCapabilities mariadb105 = new DbCapabilities("MariaDB", 10, 5, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.BASIC);

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(mariadb105));
        assertTrue(ex.getMessage().contains("Explicit reservation strategy 'UNIT_POOL_SKIP_LOCKED' requested, but detected database"));
    }

    @Test
    @DisplayName("Explicit COUNTER strategy succeeds on all database capabilities")
    void testExplicitCounterStrategySucceeds() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("COUNTER");

        DbCapabilities h2 = new DbCapabilities("H2", 2, 0, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.BASIC);
        String effective = props.resolveEffectiveStrategy(h2);

        assertEquals("COUNTER", effective);
    }
}
