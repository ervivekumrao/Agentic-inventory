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

package com.smartinventory.inventory.kafka;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * In-memory implementation of EventPublisher port for standalone tests and environments without Kafka.
 */
@Service
@ConditionalOnProperty(name = "app.messaging.provider", havingValue = "in-memory")
public class InMemoryEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(InMemoryEventPublisher.class);
    private final List<StockUpdateEvent> publishedEvents = Collections.synchronizedList(new ArrayList<>());

    @Override
    public void sendStockUpdateEvent(StockUpdateEvent event) {
        if (event != null) {
            publishedEvents.add(event);
            log.debug("InMemoryEventPublisher captured event for SKU: {}, type: {}", event.getSku(), event.getEventType());
        }
    }

    public List<StockUpdateEvent> getPublishedEvents() {
        return Collections.unmodifiableList(publishedEvents);
    }

    public void clear() {
        publishedEvents.clear();
    }
}
