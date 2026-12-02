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

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import static org.junit.jupiter.api.Assertions.*;

class DbCapabilityProbeTest {

    @ParameterizedTest(name = "Product: {0}, Ver: {1}.{2} => skip-locked={3}, syntax={4}, maturity={5}")
    @CsvSource({
            "PostgreSQL, 16, 0, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "PostgreSQL, 9, 5, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MySQL, 8, 4, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MySQL, 5, 7, false, NONE, BASIC",
            "MariaDB, 10, 6, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MariaDB, 11, 2, true, FOR_UPDATE_SKIP_LOCKED, CERTIFIED",
            "MariaDB, 10, 5, false, NONE, BASIC",
            "Microsoft SQL Server, 16, 0, true, READPAST, SUPPORTED",
            "Oracle, 23, 0, true, FOR_UPDATE_SKIP_LOCKED, EXPERIMENTAL",
            "IBM DB2, 11, 5, true, DB2_SKIP_LOCKED_DATA, EXPERIMENTAL",
            "H2, 2, 2, false, NONE, BASIC"
    })
    @DisplayName("Evaluate database capabilities for vendor and version combinations")
    void testEvaluateCapabilities(
            String productName,
            int majorVersion,
            int minorVersion,
            boolean expectedSkipLocked,
            DbCapabilities.SkipLockedSyntax expectedSyntax,
            DbCapabilities.DbMaturity expectedMaturity) {

        DbCapabilities capabilities = DbCapabilityProbe.evaluateCapabilities(productName, majorVersion, minorVersion);

        assertNotNull(capabilities);
        assertEquals(expectedSkipLocked, capabilities.supportsSkipLocked());
        assertEquals(expectedSyntax, capabilities.skipLockedSyntax());
        assertEquals(expectedMaturity, capabilities.maturity());
    }

    @Test
    @DisplayName("Null product name defaults safely to BASIC mode")
    void testNullProductNameDefaultsToBasic() {
        DbCapabilities capabilities = DbCapabilityProbe.evaluateCapabilities(null, 0, 0);

        assertNotNull(capabilities);
        assertFalse(capabilities.supportsSkipLocked());
        assertEquals(DbCapabilities.SkipLockedSyntax.NONE, capabilities.skipLockedSyntax());
        assertEquals(DbCapabilities.DbMaturity.BASIC, capabilities.maturity());
    }
}
