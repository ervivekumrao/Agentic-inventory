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

import com.smartinventory.inventory.db.DatabaseType;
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
    @DisplayName("AUTO strategy fails fast with upgrade guidance when database lacks skip-locked support")
    void testAutoStrategyFailsIfUnsupported() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("AUTO");

        DbCapabilities mysql57 = new DbCapabilities("MySQL", DatabaseType.MYSQL, 5, 7, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "unsupported");
        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(mysql57));

        assertTrue(ex.getMessage().contains("does not support strict SKIP LOCKED reservations"));
        assertTrue(ex.getMessage().contains("Upgrade to a supported database version"));
    }

    @Test
    @DisplayName("Explicit UNIT_POOL_SKIP_LOCKED fails startup if database lacks skip-locked support")
    void testExplicitUnitPoolFailsIfUnsupported() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("UNIT_POOL_SKIP_LOCKED");

        DbCapabilities mariadb105 = new DbCapabilities("MariaDB", DatabaseType.MYSQL, 10, 5, false, DbCapabilities.SkipLockedSyntax.NONE, DbCapabilities.DbMaturity.UNSUPPORTED, "unsupported");

        IllegalStateException ex = assertThrows(IllegalStateException.class, () -> props.resolveEffectiveStrategy(mariadb105));
        assertTrue(ex.getMessage().contains("does not support strict SKIP LOCKED reservations"));
    }

    @Test
    @DisplayName("COUNTER strategy is rejected under strict SKIP LOCKED policy (ADR 0027)")
    void testCounterStrategyRejected() {
        ReservationProperties props = new ReservationProperties();
        props.setStrategy("COUNTER");

        DbCapabilities postgres = new DbCapabilities("PostgreSQL", 16, 0, true, DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED, DbCapabilities.DbMaturity.CERTIFIED);
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class, () -> props.resolveEffectiveStrategy(postgres));

        assertTrue(ex.getMessage().contains("Unsupported reservation strategy"));
        assertTrue(ex.getMessage().contains("ADR 0027"));
    }
}
