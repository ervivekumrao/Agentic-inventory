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

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.model.ConsumedEvent;
import com.smartinventory.inventory.model.InventoryItem;
import com.smartinventory.inventory.model.StockTransactionType;
import com.smartinventory.inventory.repository.ConsumedEventRepository;
import com.smartinventory.inventory.security.ActorContext;
import com.smartinventory.inventory.service.InventoryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Validator;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Inbound ERP/POS webhook ingestion endpoint protected by HMAC-SHA256 signature verification,
 * 5-minute timestamp replay protection, and persistent event-ID idempotency (T6.2).
 */
@RestController
@RequestMapping(value = "/api/v1/webhooks", produces = MediaType.APPLICATION_JSON_VALUE)
@Tag(name = "Webhooks", description = "HMAC-SHA256 signed inbound ERP/POS inventory webhooks")
public class WebhookController {

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);
    private static final long MAX_TIMESTAMP_SKEW_SECONDS = 300L; // 5 minutes
    private static final java.util.regex.Pattern SOURCE_PATTERN = java.util.regex.Pattern.compile("^[A-Za-z0-9_-]{1,32}$");

    private final InventoryService inventoryService;
    private final ConsumedEventRepository consumedEventRepository;
    private final ObjectMapper objectMapper;
    private final Validator validator;
    private final String webhookSecret;
    private final boolean webhookEnabled;

    @Autowired
    public WebhookController(
            InventoryService inventoryService,
            ConsumedEventRepository consumedEventRepository,
            ObjectMapper objectMapper,
            @Autowired(required = false) Validator validator,
            @Value("${inventory.webhook.secret:${WEBHOOK_HMAC_SECRET:dev-webhook-hmac-secret-change-in-prod}}") String webhookSecret,
            @Value("${inventory.webhook.enabled:true}") boolean webhookEnabled) {
        this.inventoryService = inventoryService;
        this.consumedEventRepository = consumedEventRepository;
        this.objectMapper = objectMapper;
        this.validator = validator;
        this.webhookSecret = webhookSecret;
        this.webhookEnabled = webhookEnabled;
    }

    @PostMapping(value = "/{source}", consumes = MediaType.APPLICATION_JSON_VALUE)
    @Transactional
    @Operation(summary = "Ingest signed ERP/POS stock adjustment webhook event")
    public ResponseEntity<Map<String, Object>> receiveWebhook(
            @PathVariable String source,
            @RequestHeader(value = "X-Webhook-Signature", required = false) String signatureHeader,
            @RequestHeader(value = "X-Webhook-Timestamp", required = false) String timestampHeader,
            @RequestHeader(value = "X-Webhook-Event-Id", required = false) String eventIdHeader,
            @RequestBody String rawPayload) {

        if (!webhookEnabled) {
            return problemError(HttpStatus.NOT_FOUND, "Inbound webhooks are disabled.");
        }

        if (!SOURCE_PATTERN.matcher(source).matches()) {
            return problemError(HttpStatus.BAD_REQUEST, "Invalid webhook source identifier.");
        }

        if (webhookSecret == null || webhookSecret.isBlank()) {
            return problemError(HttpStatus.UNAUTHORIZED, "Webhook HMAC verification secret is not configured.");
        }

        Long timestampSeconds = parseTimestampSeconds(timestampHeader);
        if (timestampSeconds == null) {
            return problemError(HttpStatus.UNAUTHORIZED, "Missing or invalid X-Webhook-Timestamp header.");
        }

        long nowSeconds = Instant.now().getEpochSecond();
        if (Math.abs(nowSeconds - timestampSeconds) > MAX_TIMESTAMP_SKEW_SECONDS) {
            log.warn("Rejected stale/future webhook from source={} (ts={}, now={})", source, timestampSeconds, nowSeconds);
            return problemError(HttpStatus.UNAUTHORIZED, "Webhook timestamp outside allowed 5-minute replay window.");
        }

        if (!verifyHmacSha256(timestampHeader.trim(), rawPayload, signatureHeader)) {
            log.warn("Rejected webhook with invalid HMAC signature from source={}", source);
            return problemError(HttpStatus.UNAUTHORIZED, "Invalid or missing X-Webhook-Signature header.");
        }

        WebhookAdjustmentPayload payload;
        try {
            payload = objectMapper.readValue(rawPayload, WebhookAdjustmentPayload.class);
        } catch (Exception e) {
            return problemError(HttpStatus.BAD_REQUEST, "Malformed webhook JSON payload.");
        }

        if (validator != null) {
            var violations = validator.validate(payload);
            if (!violations.isEmpty()) {
                return problemError(HttpStatus.BAD_REQUEST, violations.iterator().next().getMessage());
            }
        }

        String eventId = (eventIdHeader != null && !eventIdHeader.isBlank())
                ? eventIdHeader.trim()
                : payload.eventId();
        if (eventId == null || eventId.isBlank()) {
            return problemError(HttpStatus.BAD_REQUEST, "Webhook eventId is required via X-Webhook-Event-Id or payload.eventId.");
        }

        String dedupeKey = ("webhook:" + source + ":" + eventId);
        if (dedupeKey.length() > 128) {
            dedupeKey = sha256Hex(dedupeKey);
        }

        if (consumedEventRepository.existsById(dedupeKey)) {
            log.info("Idempotent webhook replay ignored [source={}, eventId={}]", source, eventId);
            return ResponseEntity.ok(Map.of(
                    "status", "DUPLICATE_IGNORED",
                    "source", source,
                    "eventId", eventId
            ));
        }

        String txType = StockTransactionType.fromStringOrThrow(
                payload.transactionType() != null && !payload.transactionType().isBlank()
                        ? payload.transactionType()
                        : StockTransactionType.ADJUSTMENT.name()
        ).name();

        try {
            consumedEventRepository.saveAndFlush(new ConsumedEvent(
                    dedupeKey,
                    "webhook:" + source,
                    "webhook-ingestor",
                    sha256Hex(rawPayload)
            ));
        } catch (DataIntegrityViolationException raceDuplicate) {
            return ResponseEntity.ok(Map.of(
                    "status", "DUPLICATE_IGNORED",
                    "source", source,
                    "eventId", eventId
            ));
        }

        String prevSource = ActorContext.currentSource();
        String prevActor = ActorContext.currentActorOverride();
        ActorContext.setSource("WEBHOOK:" + source.toUpperCase());
        ActorContext.setActorOverride("WEBHOOK:" + source.toLowerCase());
        InventoryItem updated;
        try {
            updated = inventoryService.adjustStock(
                    payload.sku(),
                    payload.quantityChange(),
                    txType,
                    "WEBHOOK:" + source + ":" + eventId
            );
        } finally {
            ActorContext.setSource(prevSource);
            ActorContext.setActorOverride(prevActor);
        }

        log.info("Processed inbound webhook [source={}, eventId={}, sku={}, delta={}, newQty={}]",
                source, eventId, updated.getSku(), payload.quantityChange(), updated.getQuantity());

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "status", "PROCESSED",
                "source", source,
                "eventId", eventId,
                "sku", updated.getSku(),
                "newQuantity", updated.getQuantity()
        ));
    }

    private boolean verifyHmacSha256(String timestamp, String rawPayload, String providedSignature) {
        if (providedSignature == null || providedSignature.isBlank()) {
            return false;
        }
        String normalizedSig = providedSignature.trim();
        if (normalizedSig.regionMatches(true, 0, "sha256=", 0, 7)) {
            normalizedSig = normalizedSig.substring(7);
        }
        String expected = computeHmacHex(webhookSecret, timestamp + "." + rawPayload);
        return MessageDigest.isEqual(
                expected.toLowerCase().getBytes(StandardCharsets.UTF_8),
                normalizedSig.toLowerCase().getBytes(StandardCharsets.UTF_8)
        );
    }

    public static String computeHmacHex(String secret, String message) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(message.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException("Failed to compute HMAC-SHA256", e);
        }
    }

    private static Long parseTimestampSeconds(String header) {
        if (header == null || header.isBlank()) {
            return null;
        }
        String trimmed = header.trim();
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
            try {
                return Instant.parse(trimmed).getEpochSecond();
            } catch (Exception e) {
                return null;
            }
        }
    }

    private static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(input.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            return null;
        }
    }

    private static ResponseEntity<Map<String, Object>> problemError(HttpStatus status, String detail) {
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(Map.of(
                        "type", "urn:smartinventory:problem:webhook-error",
                        "title", status.getReasonPhrase(),
                        "status", status.value(),
                        "detail", detail,
                        "error", detail,
                        "timestamp", Instant.now()
                ));
    }

    public record WebhookAdjustmentPayload(
            @Size(max = 100)
            String eventId,
            @NotBlank(message = "SKU is required")
            @Pattern(regexp = "^[A-Za-z0-9._\\-/]{1,100}$", message = "SKU format is invalid")
            String sku,
            @NotNull(message = "quantityChange is required")
            Integer quantityChange,
            @Size(max = 64)
            String transactionType
    ) {}
}
