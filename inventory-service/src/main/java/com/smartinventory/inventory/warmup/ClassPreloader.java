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

package com.smartinventory.inventory.warmup;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationEnvironmentPreparedEvent;
import org.springframework.context.ApplicationListener;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Asynchronous Class Preloader that preloads critical Spring Boot, Hibernate,
 * Jackson, and Domain classes on a background daemon thread prior to full context refresh.
 */
public class ClassPreloader implements ApplicationListener<ApplicationEnvironmentPreparedEvent> {

    private static final Logger log = LoggerFactory.getLogger(ClassPreloader.class);

    private static final List<String> PRELOAD_CLASSES = List.of(
            "com.smartinventory.inventory.model.InventoryItem",
            "com.smartinventory.inventory.model.InventoryReservation",
            "com.smartinventory.inventory.model.InventoryReservationUnit",
            "com.smartinventory.inventory.model.StockTransaction",
            "com.smartinventory.inventory.dto.PagedResponse",
            "com.smartinventory.inventory.service.InventoryReservationService",
            "com.fasterxml.jackson.databind.ObjectMapper",
            "org.hibernate.orm.core",
            "org.springframework.security.core.context.SecurityContextHolder"
    );

    @Override
    public void onApplicationEvent(ApplicationEnvironmentPreparedEvent event) {
        CompletableFuture.runAsync(() -> {
            long startTime = System.currentTimeMillis();
            int count = 0;
            ClassLoader loader = Thread.currentThread().getContextClassLoader();
            for (String className : PRELOAD_CLASSES) {
                try {
                    Class.forName(className, false, loader);
                    count++;
                } catch (Throwable ignored) {}
            }
            log.debug("⚡ ClassPreloader preloaded {} classes in {} ms", count, System.currentTimeMillis() - startTime);
        });
    }
}
