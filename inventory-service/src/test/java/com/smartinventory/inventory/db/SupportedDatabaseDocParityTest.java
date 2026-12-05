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

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SupportedDatabaseDocParityTest {

    private Path resolveDatabaseSupportDoc() {
        Path direct = Path.of("docs/DATABASE_SUPPORT.md");
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path parent = Path.of("../docs/DATABASE_SUPPORT.md");
        if (Files.isRegularFile(parent)) {
            return parent;
        }
        Path cursor = Path.of("").toAbsolutePath();
        while (cursor != null) {
            Path candidate = cursor.resolve("docs/DATABASE_SUPPORT.md");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            cursor = cursor.getParent();
        }
        fail("Could not locate docs/DATABASE_SUPPORT.md from " + Path.of("").toAbsolutePath());
        return direct;
    }

    @Test
    @DisplayName("Every SupportedDatabase entry has its engine name, tested version, minimum, and tier in docs/DATABASE_SUPPORT.md")
    void databaseSupportDoc_containsEverySupportedDatabaseRow() throws IOException {
        Path docPath = resolveDatabaseSupportDoc();
        List<String> lines = Files.readAllLines(docPath, StandardCharsets.UTF_8);

        for (SupportedDatabase db : SupportedDatabase.values()) {
            boolean matchingRowFound = lines.stream().anyMatch(line ->
                    line.startsWith("|")
                            && line.contains(db.getEngine())
                            && line.contains(db.getTestedVersion())
                            && line.contains(db.getMinimumVersion())
                            && line.contains(db.getTier().name())
            );
            assertTrue(matchingRowFound,
                    () -> "docs/DATABASE_SUPPORT.md is missing or out-of-sync for SupportedDatabase." + db.name()
                            + " (expected row containing engine='" + db.getEngine()
                            + "', testedVersion='" + db.getTestedVersion()
                            + "', minimumVersion='" + db.getMinimumVersion()
                            + "', tier='" + db.getTier().name() + "')");
        }
    }
}
