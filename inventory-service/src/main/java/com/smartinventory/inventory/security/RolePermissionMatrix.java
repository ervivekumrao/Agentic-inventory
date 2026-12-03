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

import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

public class RolePermissionMatrix {

    private static final Map<String, Set<String>> ROLE_PERMISSIONS = Map.of(
            "ROLE_ADMIN", Set.of("inventory:read", "inventory:create", "inventory:adjust", "inventory:import", "inventory:delete", "po:create", "po:approve", "users:manage"),
            "ROLE_MANAGER", Set.of("inventory:read", "inventory:create", "inventory:adjust", "inventory:import", "po:create", "po:approve"),
            "ROLE_ENTRY_OPERATOR", Set.of("inventory:read", "inventory:create", "inventory:adjust", "po:create"),
            "ROLE_USER", Set.of("inventory:read")
    );

    public static Set<String> getPermissionsForRoles(Collection<String> roles) {
        if (roles == null || roles.isEmpty()) {
            return Set.of();
        }
        Set<String> permissions = new HashSet<>();
        for (String role : roles) {
            String normalized = role.startsWith("ROLE_") ? role : "ROLE_" + role;
            Set<String> perms = ROLE_PERMISSIONS.get(normalized.toUpperCase());
            if (perms != null) {
                permissions.addAll(perms);
            }
        }
        return Collections.unmodifiableSet(permissions);
    }
}
