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

/**
 * Thread-local context tracking active JIT warm-up execution loops.
 * Used by metric recorders and event listeners to suppress metric pollution
 * during pre-readiness warm-up cycles.
 */
public final class WarmupContext {

    private static final ThreadLocal<Boolean> WARMUP_ACTIVE = ThreadLocal.withInitial(() -> false);

    private WarmupContext() {}

    public static boolean isWarmupActive() {
        return WARMUP_ACTIVE.get();
    }

    public static void setWarmupActive(boolean active) {
        WARMUP_ACTIVE.set(active);
    }

    public static void clear() {
        WARMUP_ACTIVE.remove();
    }
}
