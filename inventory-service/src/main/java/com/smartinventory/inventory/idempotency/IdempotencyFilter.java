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

package com.smartinventory.inventory.idempotency;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.smartinventory.inventory.idempotency.IdempotencyService.LookupOutcome;
import com.smartinventory.inventory.model.IdempotencyKeyRecord;
import com.smartinventory.inventory.security.ActorContext;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ReadListener;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Enforces actor-scoped, concurrency-safe 24-hour request-body-hashed idempotency for mutating
 * inventory/PO endpoints when an {@code Idempotency-Key} header is supplied (T3.3 / R4-2).
 */
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String IDEMPOTENCY_KEY_HEADER = "Idempotency-Key";
    public static final String IDEMPOTENCY_REPLAYED_HEADER = "Idempotency-Replayed";
    private static final int MAX_KEY_LENGTH = 128;

    private static final Pattern ADJUST_PATH = Pattern.compile("^/api/inventory/[^/]+/adjust$");
    private static final Pattern PO_RECEIVE_PATH = Pattern.compile("^/api/inventory/po/[^/]+/receive$");

    private final IdempotencyService idempotencyService;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Value("${inventory.idempotency.max-body-bytes:5242880}")
    private long maxBodyBytes = 5242880;

    public IdempotencyFilter(IdempotencyService idempotencyService) {
        this.idempotencyService = idempotencyService;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String path = normalizePath(request);
        if (!HttpMethod.POST.matches(request.getMethod()) || !isSupportedEndpoint(path)) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawKey = request.getHeader(IDEMPOTENCY_KEY_HEADER);
        if (rawKey == null || rawKey.isBlank()) {
            filterChain.doFilter(request, response);
            return;
        }

        String key = rawKey.trim();
        if (key.length() > MAX_KEY_LENGTH) {
            writeJsonError(response, HttpStatus.BAD_REQUEST, "Idempotency-Key exceeds maximum length of 128 characters.");
            return;
        }

        String actor = ActorContext.currentActorOr("anonymous");

        long contentLength = request.getContentLengthLong();
        if (contentLength > maxBodyBytes) {
            writeJsonError(response, HttpStatus.PAYLOAD_TOO_LARGE, "Idempotent request body exceeds maximum allowed size of " + maxBodyBytes + " bytes.");
            return;
        }

        byte[] bodyBytes = request.getInputStream().readAllBytes();
        if (bodyBytes.length > maxBodyBytes) {
            writeJsonError(response, HttpStatus.PAYLOAD_TOO_LARGE, "Idempotent request body exceeds maximum allowed size of " + maxBodyBytes + " bytes.");
            return;
        }

        String requestHash = idempotencyService.computeRequestHash(request.getMethod(), path, bodyBytes);

        LookupOutcome outcome = idempotencyService.acquireOrLookup(actor, key, path, requestHash);
        if (outcome.status() == IdempotencyService.Status.IN_PROGRESS) {
            response.setHeader("Retry-After", "1");
            writeJsonError(
                    response,
                    HttpStatus.CONFLICT,
                    "A request with Idempotency-Key '" + key + "' is currently in progress. Please retry shortly."
            );
            return;
        }

        if (outcome.status() == IdempotencyService.Status.CONFLICT) {
            writeJsonError(
                    response,
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Idempotency-Key '" + key + "' was already used with a different request payload or endpoint."
            );
            return;
        }

        if (outcome.status() == IdempotencyService.Status.REPLAY) {
            IdempotencyKeyRecord cached = outcome.record();
            response.setStatus(cached.getResponseStatus());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            response.setHeader(IDEMPOTENCY_REPLAYED_HEADER, "true");
            response.getWriter().write(cached.getResponseBody());
            response.getWriter().flush();
            return;
        }

        CachedBodyHttpServletRequest wrappedRequest = new CachedBodyHttpServletRequest(request, bodyBytes);
        ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);

        boolean completedNormally = false;
        try {
            filterChain.doFilter(wrappedRequest, wrappedResponse);
            completedNormally = true;
        } finally {
            if (!completedNormally) {
                idempotencyService.releaseInProgress(actor, key);
            } else {
                int status = wrappedResponse.getStatus();
                if (status >= 200 && status < 300) {
                    String responseBody = new String(wrappedResponse.getContentAsByteArray(), StandardCharsets.UTF_8);
                    idempotencyService.markCompleted(actor, key, status, responseBody);
                } else {
                    idempotencyService.releaseInProgress(actor, key);
                }
                wrappedResponse.copyBodyToResponse();
            }
        }
    }

    private String normalizePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        if (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) {
            return uri.substring(ctx.length());
        }
        return uri;
    }

    private boolean isSupportedEndpoint(String path) {
        String normalized = path.startsWith("/api/v1/")
                ? "/api/" + path.substring("/api/v1/".length())
                : path;
        return "/api/inventory".equals(normalized)
                || "/api/inventory/bulk".equals(normalized)
                || "/api/inventory/po".equals(normalized)
                || "/api/inventory/import/csv".equals(normalized)
                || "/api/inventory/transfers".equals(normalized)
                || ADJUST_PATH.matcher(normalized).matches()
                || PO_RECEIVE_PATH.matcher(normalized).matches();
    }

    private void writeJsonError(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        Map<String, Object> body = Map.of(
                "type", "urn:smartinventory:problem:idempotency-error",
                "title", status.getReasonPhrase(),
                "status", status.value(),
                "detail", message,
                "error", message,
                "timestamp", Instant.now().toString()
        );
        response.getWriter().write(objectMapper.writeValueAsString(body));
        response.getWriter().flush();
    }

    private static final class CachedBodyHttpServletRequest extends HttpServletRequestWrapper {
        private final byte[] body;

        private CachedBodyHttpServletRequest(HttpServletRequest request, byte[] body) {
            super(request);
            this.body = body;
        }

        @Override
        public ServletInputStream getInputStream() {
            ByteArrayInputStream bais = new ByteArrayInputStream(body);
            return new ServletInputStream() {
                @Override
                public boolean isFinished() {
                    return bais.available() == 0;
                }

                @Override
                public boolean isReady() {
                    return true;
                }

                @Override
                public void setReadListener(ReadListener readListener) {
                    // Synchronous wrapper
                }

                @Override
                public int read() {
                    return bais.read();
                }
            };
        }

        @Override
        public BufferedReader getReader() {
            return new BufferedReader(new InputStreamReader(getInputStream(), StandardCharsets.UTF_8));
        }
    }
}
