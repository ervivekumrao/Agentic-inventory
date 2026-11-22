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
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

/**
 * Kafka implementation of the EventPublisher port.
 */
@Service
@ConditionalOnProperty(name = "app.messaging.provider", havingValue = "kafka", matchIfMissing = true)
public class KafkaProducerService implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(KafkaProducerService.class);
    private static final String TOPIC = "inventory-stock-events";
    private final KafkaTemplate<String, StockUpdateEvent> kafkaTemplate;

    @Autowired
    public KafkaProducerService(KafkaTemplate<String, StockUpdateEvent> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void sendStockUpdateEvent(StockUpdateEvent event) {
        if (event == null || kafkaTemplate == null) {
            return;
        }
        log.debug("Publishing StockUpdateEvent to Kafka topic {}: SKU={}, Quantity={}", TOPIC, event.getSku(), event.getQuantity());
        kafkaTemplate.send(TOPIC, event.getSku(), event);
    }
}
