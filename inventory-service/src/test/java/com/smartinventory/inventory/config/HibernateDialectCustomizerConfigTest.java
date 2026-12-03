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
import com.smartinventory.inventory.db.DbCapabilityProbe;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class HibernateDialectCustomizerConfigTest {

    @ParameterizedTest
    @EnumSource(DatabaseType.class)
    void customizer_shouldDeriveDialect_whenNotExplicitlySet(DatabaseType dbType) {
        DbCapabilityProbe probe = mock(DbCapabilityProbe.class);
        DbCapabilities caps = new DbCapabilities("test", dbType, 1, 0, true, DbCapabilities.SkipLockedSyntax.FOR_UPDATE_SKIP_LOCKED, DbCapabilities.DbMaturity.CERTIFIED);
        when(probe.probeCapabilities()).thenReturn(caps);

        HibernateDialectCustomizerConfig config = new HibernateDialectCustomizerConfig();
        HibernatePropertiesCustomizer customizer = config.hibernateDialectCustomizer(probe);

        Map<String, Object> props = new HashMap<>();
        customizer.customize(props);

        assertEquals(dbType.getHibernateDialect(), props.get("hibernate.dialect"));
    }

    @Test
    void customizer_shouldPreserveExplicitDialect_whenAlreadySet() {
        DbCapabilityProbe probe = mock(DbCapabilityProbe.class);
        HibernateDialectCustomizerConfig config = new HibernateDialectCustomizerConfig();
        HibernatePropertiesCustomizer customizer = config.hibernateDialectCustomizer(probe);

        Map<String, Object> props = new HashMap<>();
        props.put("hibernate.dialect", "org.hibernate.dialect.CustomDialect");
        customizer.customize(props);

        assertEquals("org.hibernate.dialect.CustomDialect", props.get("hibernate.dialect"));
    }
}
