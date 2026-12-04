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

package com.smartinventory.inventory.controller;

import com.smartinventory.inventory.config.SecurityConfig;
import com.smartinventory.inventory.db.dialect.QueryDialect;
import com.smartinventory.inventory.model.OutboxEvent;
import com.smartinventory.inventory.repository.OutboxEventRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(OutboxAdminController.class)
@Import(SecurityConfig.class)
class OutboxAdminControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OutboxEventRepository outboxEventRepository;

    @MockitoBean
    private QueryDialect queryDialect;

    @Test
    @WithMockUser(roles = "USER")
    void listDeadLetters_shouldReturn403ForNonAdmin() throws Exception {
        mockMvc.perform(get("/api/admin/outbox/dead-letters"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void listDeadLetters_shouldReturnDeadLetterEvents() throws Exception {
        OutboxEvent event = new OutboxEvent("INVENTORY", "SKU-1", "IN", "{}");
        event.setId(7L);
        event.setStatus(OutboxEvent.STATUS_DEAD_LETTER);
        event.setRetryCount(5);

        when(outboxEventRepository.findByStatusOrderByCreatedAtDesc(OutboxEvent.STATUS_DEAD_LETTER))
                .thenReturn(List.of(event));

        mockMvc.perform(get("/api/admin/outbox/dead-letters"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(7))
                .andExpect(jsonPath("$[0].aggregateId").value("SKU-1"))
                .andExpect(jsonPath("$[0].status").value("DEAD_LETTER"));
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void replayOne_shouldMoveDeadLetterToPending() throws Exception {
        OutboxEvent event = new OutboxEvent("INVENTORY", "SKU-1", "IN", "{}");
        event.setId(7L);
        event.setStatus(OutboxEvent.STATUS_DEAD_LETTER);
        event.setRetryCount(5);

        when(outboxEventRepository.findById(7L)).thenReturn(Optional.of(event));

        mockMvc.perform(post("/api/admin/outbox/dead-letters/7/replay").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"));

        assertEquals(OutboxEvent.STATUS_PENDING, event.getStatus());
        assertEquals(0, event.getRetryCount());
        verify(outboxEventRepository).save(event);
    }
}
