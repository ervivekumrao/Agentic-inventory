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

package com.smartinventory.inventory.model;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class StockTransactionTypeTest {

    @Test
    void fromStringOrThrow_acceptsAndNormalizesWhitelistedTypes() {
        assertEquals(StockTransactionType.IMPORT_ADJUSTMENT, StockTransactionType.fromStringOrThrow("import_adjustment"));
        assertEquals(StockTransactionType.ADJUSTMENT, StockTransactionType.fromStringOrThrow("  adjustment "));
        assertEquals(StockTransactionType.RESERVATION_CLAIM, StockTransactionType.fromStringOrThrow("RESERVATION_CLAIM"));
    }

    @Test
    void fromStringOrThrow_rejectsUnknownOrBlankTypes() {
        assertThrows(IllegalArgumentException.class, () -> StockTransactionType.fromStringOrThrow("INVALID_TYPE"));
        assertThrows(IllegalArgumentException.class, () -> StockTransactionType.fromStringOrThrow(" "));
        assertThrows(IllegalArgumentException.class, () -> StockTransactionType.fromStringOrThrow(null));
    }
}
