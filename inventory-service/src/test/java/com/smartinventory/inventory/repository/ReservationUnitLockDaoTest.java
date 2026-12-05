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

package com.smartinventory.inventory.repository;

import com.smartinventory.inventory.db.dialect.QueryDialectFactory;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ReservationUnitLockDaoTest {

    @Test
    void claimUnitIfAvailable_executesConditionalAvailableUpdateAndChecksRowCount() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        ReservationUnitLockDao dao = new ReservationUnitLockDao(jdbcTemplate, new QueryDialectFactory());

        Instant now = Instant.now();
        Instant exp = now.plusSeconds(300);

        when(jdbcTemplate.update(
                contains("WHERE id = ? AND status = 'AVAILABLE'"),
                eq("RES-1"),
                any(Timestamp.class),
                any(Timestamp.class),
                eq(42L)
        )).thenReturn(1, 0);

        assertTrue(dao.claimUnitIfAvailable(42L, "RES-1", now, exp));
        assertFalse(dao.claimUnitIfAvailable(42L, "RES-1", now, exp));
    }
}
