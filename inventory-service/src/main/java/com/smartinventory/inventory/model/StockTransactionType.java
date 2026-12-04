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

import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * Authoritative server-side whitelist of stock ledger transaction types (ADR 0014 + T3.2).
 */
public enum StockTransactionType {
    INITIAL,
    IN,
    OUT,
    SALE,
    RETURN,
    DAMAGE,
    TRANSFER_IN,
    TRANSFER_OUT,
    IMPORT_ADJUSTMENT,
    PO_RECEIVING,
    PURCHASE_RECEIPT,
    RESERVATION_CLAIM,
    ADJUSTMENT,
    DELETED;

    public static StockTransactionType fromStringOrThrow(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Transaction type is required. Allowed values: " + allowedValuesText());
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        try {
            return StockTransactionType.valueOf(normalized);
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Unsupported transactionType '" + raw.trim() + "'. Allowed values: " + allowedValuesText()
            );
        }
    }

    public static String allowedValuesText() {
        return Arrays.stream(values())
                .map(Enum::name)
                .collect(Collectors.joining(", "));
    }
}
