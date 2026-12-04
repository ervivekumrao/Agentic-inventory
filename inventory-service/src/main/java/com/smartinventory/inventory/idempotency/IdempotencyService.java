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

package com.smartinventory.inventory.idempotency;

import com.smartinventory.inventory.model.IdempotencyKeyRecord;
import com.smartinventory.inventory.repository.IdempotencyKeyRepository;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;

@Service
public class IdempotencyService {

    private static final Logger log = LoggerFactory.getLogger(IdempotencyService.class);
    public static final Duration DEFAULT_TTL = Duration.ofHours(24);

    private final IdempotencyKeyRepository repository;

    public IdempotencyService(IdempotencyKeyRepository repository) {
        this.repository = repository;
    }

    public String computeRequestHash(String method, String path, byte[] body) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((method + ":" + path + "\n").getBytes(StandardCharsets.UTF_8));
            if (body != null && body.length > 0) {
                digest.update(body);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    @Transactional
    public LookupOutcome lookup(String key, String requestHash) {
        Instant now = Instant.now();
        Optional<IdempotencyKeyRecord> existingOpt = repository.findById(key);
        if (existingOpt.isEmpty()) {
            return LookupOutcome.miss();
        }

        IdempotencyKeyRecord existing = existingOpt.get();
        if (!existing.getExpiresAt().isAfter(now)) {
            repository.delete(existing);
            repository.flush();
            return LookupOutcome.miss();
        }

        if (!existing.getRequestHash().equals(requestHash)) {
            return LookupOutcome.conflict();
        }

        return LookupOutcome.replay(existing);
    }

    @Transactional
    public void recordSuccess(String key, String endpoint, String requestHash, int status, String responseBody) {
        Instant now = Instant.now();
        IdempotencyKeyRecord record = new IdempotencyKeyRecord(
                key,
                endpoint,
                requestHash,
                status,
                responseBody,
                now,
                now.plus(DEFAULT_TTL)
        );
        try {
            repository.save(record);
        } catch (DataIntegrityViolationException ex) {
            log.debug("Concurrent idempotency key insert observed for key '{}'", key);
        }
    }

    @Scheduled(fixedDelayString = "${inventory.idempotency.cleanup-interval-ms:3600000}")
    @SchedulerLock(name = "IdempotencyService_cleanupExpired", lockAtLeastFor = "10s", lockAtMostFor = "5m")
    @Transactional
    public void cleanupExpiredKeys() {
        int deleted = repository.deleteExpired(Instant.now());
        if (deleted > 0) {
            log.info("Purged {} expired idempotency_keys records", deleted);
        }
    }

    public enum Status {
        MISS,
        REPLAY,
        CONFLICT
    }

    public record LookupOutcome(Status status, IdempotencyKeyRecord record) {
        public static LookupOutcome miss() {
            return new LookupOutcome(Status.MISS, null);
        }

        public static LookupOutcome replay(IdempotencyKeyRecord record) {
            return new LookupOutcome(Status.REPLAY, record);
        }

        public static LookupOutcome conflict() {
            return new LookupOutcome(Status.CONFLICT, null);
        }
    }
}
