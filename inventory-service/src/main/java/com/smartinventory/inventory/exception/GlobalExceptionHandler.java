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

package com.smartinventory.inventory.exception;

import com.smartinventory.inventory.security.pii.PiiSanitizer;
import com.smartinventory.inventory.security.sqli.SqlInjectionException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

@RestControllerAdvice
@SuppressWarnings("unused")
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static ResponseEntity<Map<String, Object>> problemResponse(
            HttpStatus status,
            String typeUrn,
            String title,
            String detail,
            Object errorField) {
        Map<String, Object> body = new HashMap<>();
        body.put("type", typeUrn);
        body.put("title", title);
        body.put("status", status.value());
        body.put("detail", detail);
        body.put("timestamp", Instant.now());
        if (errorField != null) {
            body.put("error", errorField);
        }
        return ResponseEntity.status(status)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .body(body);
    }

    @ExceptionHandler(ReservationCongestionException.class)
    public ResponseEntity<Map<String, Object>> handleReservationCongestionException(ReservationCongestionException ex) {
        log.warn("Reservation congestion intercepted: {}", ex.getMessage());

        ResponseEntity<Map<String, Object>> res = problemResponse(
                HttpStatus.TOO_MANY_REQUESTS,
                "urn:smartinventory:problem:reservation-congestion",
                "Too Many Requests",
                ex.getMessage(),
                "RESERVATION_CONGESTION"
        );
        res.getBody().put("message", ex.getMessage());
        return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS)
                .contentType(MediaType.APPLICATION_PROBLEM_JSON)
                .header("Retry-After", "1")
                .body(res.getBody());
    }

    @ExceptionHandler(RateLimitExceededException.class)
    public ResponseEntity<Map<String, Object>> handleRateLimitExceededException(RateLimitExceededException ex) {
        log.warn("Rate limit violation intercepted: {}", ex.getMessage());
        return problemResponse(
                HttpStatus.TOO_MANY_REQUESTS,
                "urn:smartinventory:problem:rate-limit-exceeded",
                "Rate Limit Exceeded",
                ex.getMessage(),
                ex.getMessage()
        );
    }

    @ExceptionHandler(SqlInjectionException.class)
    public ResponseEntity<Map<String, Object>> handleSqlInjectionException(SqlInjectionException ex) {
        log.warn("SQL injection security violation intercepted: {}", ex.getMessage());
        String msg = "Security violation: Potential SQL injection detected.";
        return problemResponse(
                HttpStatus.BAD_REQUEST,
                "urn:smartinventory:problem:invalid-input",
                "Bad Request",
                msg,
                msg
        );
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidationExceptions(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new HashMap<>();
        ex.getBindingResult().getAllErrors().forEach(error -> {
            String fieldName = ((FieldError) error).getField();
            String errorMessage = error.getDefaultMessage();
            errors.put(fieldName, PiiSanitizer.sanitize(errorMessage));
        });

        log.warn("Method argument validation failed: {}", errors);

        ResponseEntity<Map<String, Object>> res = problemResponse(
                HttpStatus.BAD_REQUEST,
                "urn:smartinventory:problem:validation-error",
                "Validation Failed",
                "One or more request fields failed validation.",
                null
        );
        res.getBody().put("errors", errors);
        return res;
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalArgumentException(IllegalArgumentException ex) {
        String sanitizedMessage = PiiSanitizer.sanitize(ex.getMessage());
        log.warn("Illegal argument exception encountered: {}", sanitizedMessage);
        return problemResponse(
                HttpStatus.BAD_REQUEST,
                "urn:smartinventory:problem:bad-request",
                "Bad Request",
                sanitizedMessage,
                sanitizedMessage
        );
    }

    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<Map<String, Object>> handleOptimisticLockingException(ObjectOptimisticLockingFailureException ex) {
        log.warn("Optimistic locking conflict detected: {}", ex.getMessage());
        String msg = "The inventory item was modified concurrently by another transaction. Please retry.";
        return problemResponse(
                HttpStatus.CONFLICT,
                "urn:smartinventory:problem:optimistic-lock-conflict",
                "Conflict",
                msg,
                msg
        );
    }

    @ExceptionHandler(SecurityException.class)
    public ResponseEntity<Map<String, Object>> handleSecurityException(SecurityException ex) {
        String sanitizedMessage = PiiSanitizer.sanitize(ex.getMessage());
        log.warn("Security exception (access denied) encountered: {}", sanitizedMessage);
        String msg = sanitizedMessage != null ? sanitizedMessage : "Access Denied: Permission denied.";
        return problemResponse(
                HttpStatus.FORBIDDEN,
                "urn:smartinventory:problem:forbidden",
                "Forbidden",
                msg,
                msg
        );
    }

    @ExceptionHandler(IllegalStateException.class)
    public ResponseEntity<Map<String, Object>> handleIllegalStateException(IllegalStateException ex) {
        String sanitizedMessage = PiiSanitizer.sanitize(ex.getMessage());
        log.warn("Illegal state conflict exception encountered: {}", sanitizedMessage);
        return problemResponse(
                HttpStatus.CONFLICT,
                "urn:smartinventory:problem:conflict",
                "Conflict",
                sanitizedMessage,
                sanitizedMessage
        );
    }

    @ExceptionHandler(org.springframework.security.access.AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDeniedException(org.springframework.security.access.AccessDeniedException ex) {
        log.warn("Access denied exception: {}", ex.getMessage());
        String msg = "Access Denied: You do not have permission to execute this operation.";
        return problemResponse(
                HttpStatus.FORBIDDEN,
                "urn:smartinventory:problem:access-denied",
                "Forbidden",
                msg,
                msg
        );
    }

    @ExceptionHandler(org.springframework.security.core.AuthenticationException.class)
    public ResponseEntity<Map<String, Object>> handleAuthenticationException(org.springframework.security.core.AuthenticationException ex) {
        log.warn("Authentication exception: {}", ex.getMessage());
        String msg = "Unauthorized: Authentication required.";
        return problemResponse(
                HttpStatus.UNAUTHORIZED,
                "urn:smartinventory:problem:unauthorized",
                "Unauthorized",
                msg,
                msg
        );
    }

    @ExceptionHandler(org.springframework.web.servlet.resource.NoResourceFoundException.class)
    public ResponseEntity<Map<String, Object>> handleNoResourceFoundException(org.springframework.web.servlet.resource.NoResourceFoundException ex) {
        log.warn("Static resource not found: {}", ex.getResourcePath());
        String msg = "The requested static resource was not found: " + ex.getResourcePath();
        return problemResponse(
                HttpStatus.NOT_FOUND,
                "urn:smartinventory:problem:not-found",
                "Not Found",
                msg,
                msg
        );
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, Object>> handleGenericException(Exception ex) {
        log.error("Unhandled exception caught in GlobalExceptionHandler", ex);
        String msg = "An internal server error occurred.";
        return problemResponse(
                HttpStatus.INTERNAL_SERVER_ERROR,
                "urn:smartinventory:problem:internal-error",
                "Internal Server Error",
                msg,
                msg
        );
    }
}
