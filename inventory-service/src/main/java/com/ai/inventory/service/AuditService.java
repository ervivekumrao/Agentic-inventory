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

package com.ai.inventory.service;

import com.ai.inventory.model.AuditEvent;
import com.ai.inventory.repository.AuditEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

@Service
public class AuditService {

    private final AuditEventRepository auditEventRepository;

    @Value("${app.audit.retention-days:90}")
    private int retentionDays;

    public AuditService(AuditEventRepository auditEventRepository) {
        this.auditEventRepository = auditEventRepository;
    }

    @Transactional
    public AuditEvent logEvent(String actor, String action, String entityType, String entityId, String details) {
        AuditEvent event = new AuditEvent(actor, action, entityType, entityId, details);
        populateRequestMetadata(event);
        return auditEventRepository.save(event);
    }

    private void populateRequestMetadata(AuditEvent event) {
        var attrs = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        if (attrs instanceof org.springframework.web.context.request.ServletRequestAttributes servletAttrs) {
            var request = servletAttrs.getRequest();
            String reqId = request.getHeader("X-Correlation-ID");
            if (reqId == null || reqId.isBlank()) {
                reqId = request.getHeader("X-Request-ID");
            }
            event.setRequestId(truncate(reqId, 100));
            event.setClientIp(truncate(request.getRemoteAddr(), 64));
            event.setUserAgent(truncate(request.getHeader("User-Agent"), 512));
        }
    }

    private static String truncate(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.length() <= maxLen ? trimmed : trimmed.substring(0, maxLen);
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> getAuditEvents(Pageable pageable) {
        return auditEventRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Scheduled(cron = "${app.audit.purge-cron:0 0 2 * * *}")
    @Transactional
    public long purgeExpiredAuditEvents() {
        if (retentionDays <= 0) return 0;
        Instant cutoff = Instant.now().minus(retentionDays, ChronoUnit.DAYS);
        return auditEventRepository.deleteByCreatedAtBefore(cutoff);
    }
}
