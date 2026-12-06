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

import com.smartinventory.inventory.model.IdempotencyKeyId;
import com.smartinventory.inventory.model.IdempotencyKeyRecord;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;

@Repository
public interface IdempotencyKeyRepository extends JpaRepository<IdempotencyKeyRecord, IdempotencyKeyId> {

    @Modifying
    @Query("DELETE FROM IdempotencyKeyRecord r WHERE r.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);

    @Modifying
    @Query("DELETE FROM IdempotencyKeyRecord r WHERE r.actor = :actor AND r.idempotencyKey = :key AND r.status = 'IN_PROGRESS'")
    int deleteInProgress(@Param("actor") String actor, @Param("key") String key);

    @Modifying
    @Query("UPDATE IdempotencyKeyRecord r SET r.createdAt = :now, r.expiresAt = :expiresAt, r.endpoint = :endpoint, r.requestHash = :requestHash WHERE r.actor = :actor AND r.idempotencyKey = :key AND r.status = 'IN_PROGRESS' AND r.createdAt = :seenCreatedAt")
    int takeoverStaleInProgress(
            @Param("actor") String actor,
            @Param("key") String key,
            @Param("requestHash") String requestHash,
            @Param("endpoint") String endpoint,
            @Param("now") Instant now,
            @Param("expiresAt") Instant expiresAt,
            @Param("seenCreatedAt") Instant seenCreatedAt
    );
}
