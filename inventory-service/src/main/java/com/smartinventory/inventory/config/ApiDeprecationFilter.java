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

package com.smartinventory.inventory.config;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Emits standard RFC 8594 / HTTP Deprecation headers on unversioned legacy {@code /api/**} endpoints
 * pointing clients to their {@code /api/v1/**} successors (T6.1).
 */
@Component
public class ApiDeprecationFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        String uri = request.getRequestURI();
        String ctx = request.getContextPath();
        String path = (ctx != null && !ctx.isEmpty() && uri.startsWith(ctx)) ? uri.substring(ctx.length()) : uri;

        if (path.startsWith("/api/") && !path.startsWith("/api/v1/")) {
            String successor = "/api/v1/" + path.substring("/api/".length());
            response.setHeader("Deprecation", "true");
            response.setHeader("Sunset", "Wed, 31 Dec 2026 23:59:59 GMT");
            response.addHeader("Link", "<" + successor + ">; rel=\"successor-version\"");
        }

        filterChain.doFilter(request, response);
    }
}
