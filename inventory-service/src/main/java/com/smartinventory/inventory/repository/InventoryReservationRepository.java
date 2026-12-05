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

import com.smartinventory.inventory.model.InventoryReservation;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

@Repository
public interface InventoryReservationRepository extends JpaRepository<InventoryReservation, String> {
    List<InventoryReservation> findByStatusAndExpiresAtBefore(String status, Instant threshold);
    List<InventoryReservation> findTop500ByStatusAndExpiresAtBefore(String status, Instant threshold);
    List<InventoryReservation> findByStatus(String status);
    long countBySkuAndStatus(String sku, String status);

    @Query("SELECT COUNT(r) FROM InventoryReservation r WHERE r.allocationStrategy = :strategy AND r.status NOT IN :terminalStatuses")
    long countNonTerminalByAllocationStrategy(
            @Param("strategy") String strategy,
            @Param("terminalStatuses") Collection<String> terminalStatuses
    );

    @Query("SELECT r.sku, COALESCE(r.allocationStrategy, 'UNIT_POOL_SKIP_LOCKED'), COALESCE(SUM(r.quantity), 0) " +
           "FROM InventoryReservation r WHERE r.status = :status GROUP BY r.sku, COALESCE(r.allocationStrategy, 'UNIT_POOL_SKIP_LOCKED')")
    List<Object[]> sumQuantityBySkuAndStrategyForStatus(@Param("status") String status);

    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true, flushAutomatically = true)
    @org.springframework.data.jpa.repository.Query("UPDATE InventoryReservation r SET r.status = :newStatus WHERE r.reservationId = :id AND r.status = :expectedStatus")
    int updateStatusAtomic(@org.springframework.data.repository.query.Param("id") String id, @org.springframework.data.repository.query.Param("newStatus") String newStatus, @org.springframework.data.repository.query.Param("expectedStatus") String expectedStatus);
}
