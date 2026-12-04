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

package com.smartinventory.inventory.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Resolves the authenticated principal (JWT subject) and request source for audit columns
 * such as {@code stock_transactions.created_by} and {@code stock_transactions.source}.
 */
public final class ActorContext {

    private static final ThreadLocal<String> ACTOR_OVERRIDE = new ThreadLocal<>();
    private static final ThreadLocal<String> SOURCE_OVERRIDE = new ThreadLocal<>();

    private ActorContext() {}

    public static String currentActorOr(String fallback) {
        String override = ACTOR_OVERRIDE.get();
        if (override != null && !override.isBlank()) {
            return override.length() > 100 ? override.substring(0, 100) : override;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return fallback;
        }
        String name = auth.getName();
        if (name == null || name.isBlank() || "anonymousUser".equalsIgnoreCase(name)) {
            return fallback;
        }
        return name.length() > 100 ? name.substring(0, 100) : name;
    }

    public static String currentActorOverride() {
        return ACTOR_OVERRIDE.get();
    }

    public static void setActorOverride(String actor) {
        if (actor == null || actor.isBlank()) {
            ACTOR_OVERRIDE.remove();
        } else {
            ACTOR_OVERRIDE.set(actor.length() > 100 ? actor.substring(0, 100) : actor);
        }
    }

    public static String currentSource() {
        return SOURCE_OVERRIDE.get();
    }

    public static String currentSourceOr(String fallback) {
        String override = SOURCE_OVERRIDE.get();
        if (override != null && !override.isBlank()) {
            return override.length() > 64 ? override.substring(0, 64) : override;
        }
        return fallback;
    }

    public static void setSource(String source) {
        if (source == null || source.isBlank()) {
            SOURCE_OVERRIDE.remove();
        } else {
            SOURCE_OVERRIDE.set(source.length() > 64 ? source.substring(0, 64) : source);
        }
    }
}
