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

package com.ai.inventory.controller;

import com.ai.inventory.model.OutboxEvent;
import com.ai.inventory.repository.OutboxEventRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * ADMIN-only controller for inspecting and replaying dead-lettered transactional outbox events (T5.3).
 */
@RestController
@RequestMapping(value = {"/api/v1/admin/outbox/dead-letters", "/api/admin/outbox/dead-letters"}, produces = MediaType.APPLICATION_JSON_VALUE)
@PreAuthorize("hasRole('ADMIN')")
public class OutboxAdminController {

    private static final Logger log = LoggerFactory.getLogger(OutboxAdminController.class);

    private final OutboxEventRepository outboxEventRepository;
    private final com.ai.inventory.service.AuditService auditService;

    public OutboxAdminController(OutboxEventRepository outboxEventRepository) {
        this(outboxEventRepository, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public OutboxAdminController(
            OutboxEventRepository outboxEventRepository,
            @org.springframework.beans.factory.annotation.Autowired(required = false) com.ai.inventory.service.AuditService auditService) {
        this.outboxEventRepository = outboxEventRepository;
        this.auditService = auditService;
    }

    private void audit(String action, String entityId, String details) {
        if (auditService == null) {
            return;
        }
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String actor = (auth != null && auth.getName() != null) ? auth.getName() : "system";
        auditService.logEvent(actor, action, "OUTBOX", entityId, details);
    }

    @GetMapping
    public ResponseEntity<List<DeadLetterEventDto>> listDeadLetters() {
        List<DeadLetterEventDto> items = outboxEventRepository
                .findByStatusOrderByCreatedAtDesc(OutboxEvent.STATUS_DEAD_LETTER)
                .stream()
                .map(DeadLetterEventDto::from)
                .toList();
        return ResponseEntity.ok(items);
    }

    @PostMapping("/{id}/replay")
    @Transactional
    public ResponseEntity<Map<String, Object>> replayOne(@PathVariable Long id) {
        Optional<OutboxEvent> found = outboxEventRepository.findById(id);
        if (found.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of(
                    "error", "Outbox event not found: " + id
            ));
        }

        OutboxEvent event = found.get();
        if (!OutboxEvent.STATUS_DEAD_LETTER.equals(event.getStatus())) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of(
                    "id", id,
                    "status", event.getStatus(),
                    "error", "Only DEAD_LETTER outbox events can be replayed"
            ));
        }

        event.setStatus(OutboxEvent.STATUS_PENDING);
        event.setRetryCount(0);
        event.setSentAt(null);
        outboxEventRepository.save(event);
        audit("OUTBOX_REPLAYED", String.valueOf(id), "Replayed dead-letter event aggregateId=" + event.getAggregateId());

        log.info("ADMIN replayed DEAD_LETTER outbox event {} (aggregateId={})", id, event.getAggregateId());
        return ResponseEntity.ok(Map.of(
                "id", id,
                "status", OutboxEvent.STATUS_PENDING,
                "message", "Outbox event queued for replay."
        ));
    }

    @PostMapping("/replay-all")
    @Transactional
    public ResponseEntity<Map<String, Object>> replayAll() {
        List<OutboxEvent> deadLetters = outboxEventRepository.findByStatusOrderByCreatedAtDesc(OutboxEvent.STATUS_DEAD_LETTER);
        for (OutboxEvent event : deadLetters) {
            event.setStatus(OutboxEvent.STATUS_PENDING);
            event.setRetryCount(0);
            event.setSentAt(null);
        }
        outboxEventRepository.saveAll(deadLetters);
        audit("OUTBOX_REPLAYED_ALL", "all", "Replayed " + deadLetters.size() + " dead-letter event(s)");

        log.info("ADMIN replayed {} DEAD_LETTER outbox events back to PENDING", deadLetters.size());
        return ResponseEntity.ok(Map.of(
                "replayedCount", deadLetters.size(),
                "status", OutboxEvent.STATUS_PENDING,
                "message", deadLetters.size() + " dead-letter event(s) queued for replay."
        ));
    }

    public record DeadLetterEventDto(
            Long id,
            String aggregateType,
            String aggregateId,
            String eventType,
            String status,
            Integer retryCount,
            Instant createdAt
    ) {
        public static DeadLetterEventDto from(OutboxEvent e) {
            return new DeadLetterEventDto(
                    e.getId(),
                    e.getAggregateType(),
                    e.getAggregateId(),
                    e.getEventType(),
                    e.getStatus(),
                    e.getRetryCount(),
                    e.getCreatedAt()
            );
        }
    }
}
