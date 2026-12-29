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

import com.ai.inventory.service.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Verifies every mutating HTTP handler (POST/PUT/PATCH/DELETE) in inventory-service controllers
 * belongs to a controller wired with {@link AuditService} or is explicitly allow-listed.
 */
class MutatingEndpointAuditCoverageTest {

    private static final List<Class<?>> CONTROLLERS = List.of(
            AdminAuditController.class,
            AiAgentController.class,
            AuthController.class,
            BrandingAssetController.class,
            BrandingController.class,
            InventoryController.class,
            InventoryReservationController.class,
            LocationController.class,
            MultiLoggerController.class,
            OutboxAdminController.class,
            PurchaseOrderController.class,
            ReconciliationController.class,
            RuntimeConfigController.class,
            SystemAboutController.class,
            SystemCapabilitiesController.class,
            SystemRuntimeController.class,
            UserFeedbackController.class,
            UserManagementController.class,
            UserProfileController.class,
            WebManifestController.class,
            WebhookController.class
    );

    /**
     * Explicit allow-list of mutating handlers that are either non-administrative/read-like,
     * self-logged in their own table, or pending future audit wiring.
     */
    private static final Set<String> ALLOW_LIST = Set.of(
            "AiAgentController#chatWithAgent",
            "AiAgentController#generatePurchaseOrderDraft",
            "UserFeedbackController#submitFeedback",
            "WebhookController#receiveWebhook",
            "LocationController#createLocation",
            "MultiLoggerController#updateLoggerLevel",
            "OutboxAdminController#replayOne",
            "OutboxAdminController#replayAll",
            "PurchaseOrderController#createPurchaseOrder",
            "PurchaseOrderController#approvePurchaseOrder",
            "PurchaseOrderController#receivePurchaseOrder",
            "PurchaseOrderController#createSupplier"
    );

    @Test
    void allMutatingHandlers_areAuditedOrAllowListed() {
        List<String> uncovered = new ArrayList<>();
        for (Class<?> controller : CONTROLLERS) {
            boolean hasAuditField = Arrays.stream(controller.getDeclaredFields())
                    .map(Field::getType)
                    .anyMatch(AuditService.class::equals);
            if (hasAuditField) {
                continue;
            }
            for (Method method : controller.getDeclaredMethods()) {
                boolean isMutating = method.isAnnotationPresent(PostMapping.class)
                        || method.isAnnotationPresent(PutMapping.class)
                        || method.isAnnotationPresent(PatchMapping.class)
                        || method.isAnnotationPresent(DeleteMapping.class);
                if (!isMutating) {
                    continue;
                }
                String key = controller.getSimpleName() + "#" + method.getName();
                if (!ALLOW_LIST.contains(key)) {
                    uncovered.add(key);
                }
            }
        }
        assertTrue(uncovered.isEmpty(),
                "Mutating endpoints missing AuditService wiring (or explicit allow-list entry): " + uncovered);
    }
}
