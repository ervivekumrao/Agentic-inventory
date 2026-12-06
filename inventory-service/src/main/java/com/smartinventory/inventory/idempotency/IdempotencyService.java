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

import com.smartinventory.inventory.model.IdempotencyKeyId;
import com.smartinventory.inventory.model.IdempotencyKeyRecord;
import com.smartinventory.inventory.repository.IdempotencyKeyRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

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
    @Value("${inventory.idempotency.in-progress-timeout:PT5M}")
    private Duration inProgressTimeout = Duration.ofMinutes(5);
    public static final int MAX_STORED_BODY_LENGTH = 8192;
    private static final int MAX_ACTOR_LENGTH = 128;

    private final IdempotencyKeyRepository repository;
    private final TransactionTemplate requiresNewTx;

    @PersistenceContext
    private EntityManager entityManager;

    public IdempotencyService(
            IdempotencyKeyRepository repository,
            PlatformTransactionManager transactionManager) {
        this.repository = repository;
        TransactionTemplate template = new TransactionTemplate(transactionManager);
        template.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.requiresNewTx = template;
    }

    public String normalizeActor(String actor) {
        if (actor == null || actor.isBlank()) {
            return "anonymous";
        }
        String trimmed = actor.trim();
        return trimmed.length() > MAX_ACTOR_LENGTH ? trimmed.substring(0, MAX_ACTOR_LENGTH) : trimmed;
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

    /**
     * Atomically reserves {@code (actor, key)} in {@code IN_PROGRESS} state before the request executes,
     * or returns the existing state ({@code IN_PROGRESS}, {@code REPLAY}, or {@code CONFLICT}).
     */
    public LookupOutcome acquireOrLookup(String rawActor, String key, String endpoint, String requestHash) {
        String actor = normalizeActor(rawActor);
        for (int attempt = 0; attempt < 2; attempt++) {
            if (tryInsertInProgress(actor, key, endpoint, requestHash)) {
                return LookupOutcome.acquired();
            }

            LookupOutcome inspected = requiresNewTx.execute(status -> {
                Instant now = Instant.now();
                Optional<IdempotencyKeyRecord> existingOpt = repository.findById(new IdempotencyKeyId(actor, key));
                if (existingOpt.isEmpty()) {
                    return null; // Concurrent cleanup/5xx release happened; retry insert
                }

                IdempotencyKeyRecord existing = existingOpt.get();
                if (!existing.getExpiresAt().isAfter(now)) {
                    repository.delete(existing);
                    repository.flush();
                    return null; // Expired row purged; retry insert
                }

                if (IdempotencyKeyRecord.STATUS_IN_PROGRESS.equals(existing.getStatus())) {
                    if (existing.getCreatedAt().plus(inProgressTimeout).isBefore(now)) {
                        int takeoverCount = repository.takeoverStaleInProgress(actor, key, requestHash, endpoint, now, now.plus(DEFAULT_TTL), existing.getCreatedAt());
                        if (takeoverCount > 0) {
                            return LookupOutcome.acquired();
                        }
                    }
                    return LookupOutcome.inProgress();
                }

                if (!existing.getRequestHash().equals(requestHash)) {
                    return LookupOutcome.conflict();
                }

                return LookupOutcome.replay(existing);
            });

            if (inspected != null) {
                return inspected;
            }
        }
        return LookupOutcome.inProgress();
    }

    private boolean tryInsertInProgress(String actor, String key, String endpoint, String requestHash) {
        try {
            return Boolean.TRUE.equals(requiresNewTx.execute(status -> {
                Instant now = Instant.now();
                IdempotencyKeyRecord record = new IdempotencyKeyRecord(
                        actor,
                        key,
                        IdempotencyKeyRecord.STATUS_IN_PROGRESS,
                        endpoint,
                        requestHash,
                        0,
                        "",
                        now,
                        now.plus(DEFAULT_TTL)
                );
                entityManager.persist(record);
                entityManager.flush();
                return Boolean.TRUE;
            }));
        } catch (RuntimeException ex) {
            if (isUniqueConstraintViolation(ex)) {
                log.debug("Concurrent idempotency reservation observed for actor='{}', key='{}'", actor, key);
                return false;
            }
            throw ex;
        }
    }

    private static boolean isUniqueConstraintViolation(Throwable ex) {
        Throwable curr = ex;
        while (curr != null) {
            if (curr instanceof DataIntegrityViolationException
                    || curr instanceof jakarta.persistence.EntityExistsException
                    || curr instanceof org.hibernate.exception.ConstraintViolationException
                    || curr instanceof java.sql.SQLIntegrityConstraintViolationException) {
                return true;
            }
            if (curr instanceof java.sql.SQLException sqlEx) {
                String sqlState = sqlEx.getSQLState();
                if (sqlState != null && sqlState.startsWith("23")) {
                    return true;
                }
            }
            curr = curr.getCause();
        }
        return false;
    }

    public void markCompleted(String rawActor, String key, int responseStatus, String responseBody) {
        String actor = normalizeActor(rawActor);
        String bodyToStore = capResponseBody(responseStatus, responseBody);
        requiresNewTx.executeWithoutResult(tx ->
                repository.findById(new IdempotencyKeyId(actor, key)).ifPresent(record -> {
                    record.setStatus(IdempotencyKeyRecord.STATUS_COMPLETED);
                    record.setResponseStatus(responseStatus);
                    record.setResponseBody(bodyToStore);
                    repository.saveAndFlush(record);
                })
        );
    }

    public void releaseInProgress(String rawActor, String key) {
        String actor = normalizeActor(rawActor);
        requiresNewTx.executeWithoutResult(tx -> repository.deleteInProgress(actor, key));
    }

    static String capResponseBody(int status, String responseBody) {
        if (responseBody == null) {
            return "";
        }
        if (responseBody.length() <= MAX_STORED_BODY_LENGTH) {
            return responseBody;
        }
        return "{\"idempotentReplay\":true,\"status\":" + status
                + ",\"message\":\"Response exceeded 8192 character cache limit; status replayed.\"}";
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
        ACQUIRED,
        IN_PROGRESS,
        REPLAY,
        CONFLICT
    }

    public record LookupOutcome(Status status, IdempotencyKeyRecord record) {
        public static LookupOutcome acquired() {
            return new LookupOutcome(Status.ACQUIRED, null);
        }

        public static LookupOutcome inProgress() {
            return new LookupOutcome(Status.IN_PROGRESS, null);
        }

        public static LookupOutcome replay(IdempotencyKeyRecord record) {
            return new LookupOutcome(Status.REPLAY, record);
        }

        public static LookupOutcome conflict() {
            return new LookupOutcome(Status.CONFLICT, null);
        }
    }
}
