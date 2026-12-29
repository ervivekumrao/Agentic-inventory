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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@DataJpaTest
class AuditServiceTest {

    @Autowired
    private AuditEventRepository auditEventRepository;

    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditService = new AuditService(auditEventRepository);
    }

    @Test
    void testLogEventWritesRow() {
        AuditEvent event = auditService.logEvent("admin", "USER_CREATED", "USER", "john_doe", "Created user john_doe");
        assertNotNull(event.getId());
        assertEquals("admin", event.getActor());
        assertEquals("USER_CREATED", event.getAction());
        assertEquals("USER", event.getEntityType());
        assertEquals("john_doe", event.getEntityId());

        Page<AuditEvent> events = auditService.getAuditEvents(PageRequest.of(0, 10));
        assertEquals(1, events.getTotalElements());
        assertEquals("admin", events.getContent().get(0).getActor());
    }

    @Test
    void testLogEventCapturesRequestMetadataWhenRequestPresent() {
        var req = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/admin/users");
        req.setRemoteAddr("10.20.30.40");
        req.addHeader("X-Correlation-ID", "corr-12345");
        req.addHeader("User-Agent", "AuditTestAgent/1.0");
        org.springframework.web.context.request.RequestContextHolder.setRequestAttributes(
                new org.springframework.web.context.request.ServletRequestAttributes(req));
        try {
            AuditEvent event = auditService.logEvent("admin", "ROLE_CHANGED", "USER", "alice", "Granted ADMIN");
            assertEquals("corr-12345", event.getRequestId());
            assertEquals("10.20.30.40", event.getClientIp());
            assertEquals("AuditTestAgent/1.0", event.getUserAgent());
        } finally {
            org.springframework.web.context.request.RequestContextHolder.resetRequestAttributes();
        }
    }
}
