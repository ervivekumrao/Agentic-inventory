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

public record DbCapabilities(
        String product,
        DatabaseType dialectType,
        int majorVersion,
        int minorVersion,
        boolean supportsSkipLocked,
        SkipLockedSyntax skipLockedSyntax,
        DbMaturity maturity,
        String probeResult,
        String failureReason
) {
    public DbCapabilities {
        probeResult = (probeResult == null || probeResult.isBlank()) ? "metadata" : probeResult;
    }

    public DbCapabilities(
            String product,
            DatabaseType dialectType,
            int majorVersion,
            int minorVersion,
            boolean supportsSkipLocked,
            SkipLockedSyntax skipLockedSyntax,
            DbMaturity maturity,
            String probeResult
    ) {
        this(product, dialectType, majorVersion, minorVersion, supportsSkipLocked, skipLockedSyntax, maturity, probeResult, null);
    }

    public DbCapabilities(
            String product,
            DatabaseType dialectType,
            int majorVersion,
            int minorVersion,
            boolean supportsSkipLocked,
            SkipLockedSyntax skipLockedSyntax,
            DbMaturity maturity
    ) {
        this(product, dialectType, majorVersion, minorVersion, supportsSkipLocked, skipLockedSyntax, maturity, "metadata", null);
    }

    public DbCapabilities(
            String product,
            int majorVersion,
            int minorVersion,
            boolean supportsSkipLocked,
            SkipLockedSyntax skipLockedSyntax,
            DbMaturity maturity
    ) {
        this(
                product,
                DatabaseType.fromProductName(product != null ? product : "H2"),
                majorVersion,
                minorVersion,
                supportsSkipLocked,
                skipLockedSyntax,
                maturity,
                "metadata",
                null
        );
    }

    public enum SkipLockedSyntax {
        FOR_UPDATE_SKIP_LOCKED,
        READPAST,
        DB2_SKIP_LOCKED_DATA,
        NONE
    }

    public enum DbMaturity {
        CERTIFIED,
        SUPPORTED,
        EXPERIMENTAL,
        TEST_ONLY,
        UNSUPPORTED
    }
}
