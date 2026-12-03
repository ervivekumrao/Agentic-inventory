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

package com.smartinventory.inventory.dto;

import java.util.List;

public class AuthResponse {

    private String accessToken;
    private String tokenType = "Bearer";
    private long expiresIn;
    private String username;
    private String fullName;
    private String email;
    private List<String> roles;
    private java.util.Collection<String> permissions;

    public AuthResponse() {}

    public AuthResponse(String accessToken, long expiresIn, String username, List<String> roles) {
        this(accessToken, expiresIn, username, null, null, roles);
    }

    public AuthResponse(String accessToken, long expiresIn, String username, String fullName, String email, List<String> roles) {
        this.accessToken = accessToken;
        this.expiresIn = expiresIn;
        this.username = username;
        this.fullName = fullName;
        this.email = email;
        this.roles = roles;
        this.permissions = com.smartinventory.inventory.security.RolePermissionMatrix.getPermissionsForRoles(roles);
    }

    public String getAccessToken() {
        return accessToken;
    }

    public void setAccessToken(String accessToken) {
        this.accessToken = accessToken;
    }

    public String getTokenType() {
        return tokenType;
    }

    public void setTokenType(String tokenType) {
        this.tokenType = tokenType;
    }

    public long getExpiresIn() {
        return expiresIn;
    }

    public void setExpiresIn(long expiresIn) {
        this.expiresIn = expiresIn;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public List<String> getRoles() {
        return roles;
    }

    public void setRoles(List<String> roles) {
        this.roles = roles;
        this.permissions = com.smartinventory.inventory.security.RolePermissionMatrix.getPermissionsForRoles(roles);
    }

    public java.util.Collection<String> getPermissions() {
        return permissions;
    }

    public void setPermissions(java.util.Collection<String> permissions) {
        this.permissions = permissions;
    }
}
