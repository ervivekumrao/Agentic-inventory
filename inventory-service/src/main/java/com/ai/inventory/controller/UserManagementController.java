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

package com.ai.inventory.controller;

import com.ai.inventory.model.RoleEntity;
import com.ai.inventory.model.UserEntity;
import com.ai.inventory.repository.RoleRepository;
import com.ai.inventory.repository.UserRepository;
import com.ai.inventory.security.pii.MaskStrategy;
import com.ai.inventory.security.pii.PiiData;
import com.ai.inventory.security.pii.PiiLogSanitizer;
import com.ai.inventory.security.pii.PiiType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import com.ai.inventory.config.BrandingProperties;
import com.ai.inventory.service.AuditService;

@RestController
@RequestMapping(value = {"/api/v1/admin", "/api/admin"}, produces = MediaType.APPLICATION_JSON_VALUE)
public class UserManagementController {

    private static final Logger log = LoggerFactory.getLogger(UserManagementController.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final BrandingProperties brandingProperties;
    private final AuditService auditService;

    public UserManagementController(UserRepository userRepository,
                                  RoleRepository roleRepository,
                                  PasswordEncoder passwordEncoder,
                                  BrandingProperties brandingProperties) {
        this(userRepository, roleRepository, passwordEncoder, brandingProperties, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public UserManagementController(UserRepository userRepository,
                                  RoleRepository roleRepository,
                                  PasswordEncoder passwordEncoder,
                                  @org.springframework.beans.factory.annotation.Autowired(required = false) BrandingProperties brandingProperties,
                                  @org.springframework.beans.factory.annotation.Autowired(required = false) AuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.brandingProperties = brandingProperties != null ? brandingProperties : new BrandingProperties();
        this.auditService = auditService;
    }

    @GetMapping("/users")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    public ResponseEntity<List<UserResponseDto>> getAllUsers() {
        log.debug("GET /api/admin/users requested");
        List<UserResponseDto> users = userRepository.findAll().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
        return ResponseEntity.ok(users);
    }

    public ResponseEntity<UserResponseDto> createUser(CreateUserRequest request) {
        return createUser(request, null);
    }

    @PostMapping(value = "/users", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER') or @userRepository.count() == 0")
    public ResponseEntity<UserResponseDto> createUser(@Valid @RequestBody CreateUserRequest request, java.security.Principal principal) {
        String cleanUsername = request.username().trim();
        log.debug("POST /api/admin/users requested for username: {}", PiiLogSanitizer.mask(cleanUsername));
        if (userRepository.existsByUsername(cleanUsername)) {
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        if (!isEmailDomainAllowed(request.email())) {
            log.warn("User creation rejected: email domain not in whitelist: {}", PiiLogSanitizer.mask(request.email()));
            return ResponseEntity.badRequest().build();
        }

        var passwordViolation = com.ai.inventory.security.PasswordPolicy.validate(request.password());
        if (passwordViolation.isPresent()) {
            log.warn("User creation rejected for {}: {}", PiiLogSanitizer.mask(cleanUsername), passwordViolation.get());
            return ResponseEntity.badRequest().build();
        }

        UserEntity user = new UserEntity(cleanUsername, passwordEncoder.encode(request.password()));
        if (request.fullName() != null && !request.fullName().isBlank()) {
            user.setFullName(request.fullName().trim());
        }
        if (request.email() != null && !request.email().isBlank()) {
            user.setEmail(request.email().trim());
        }

        if (request.roles() != null && !request.roles().isEmpty()) {
            Set<RoleEntity> roles = request.roles().stream()
                    .map(rawName -> {
                        String clean = rawName.trim().toUpperCase();
                        String roleName = clean.startsWith("ROLE_") ? clean : "ROLE_" + clean;
                        return roleRepository.findByName(roleName)
                                .orElseGet(() -> roleRepository.save(new RoleEntity(roleName, "Role " + roleName)));
                    })
                    .collect(Collectors.toSet());
            user.setRoles(roles);
        } else {
            RoleEntity defaultRole = roleRepository.findByName("ROLE_USER")
                    .orElseGet(() -> roleRepository.save(new RoleEntity("ROLE_USER", "Role ROLE_USER")));
            user.addRole(defaultRole);
        }

        UserEntity savedUser = userRepository.save(user);
        log.info("User created successfully: {}", PiiLogSanitizer.mask(savedUser.getUsername()));
        audit(principal, "USER_CREATED", savedUser.getUsername(), "Created user " + savedUser.getUsername());
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(savedUser));
    }

    public ResponseEntity<UserResponseDto> updateUser(Long userId, UpdateUserRequest request) {
        return updateUser(userId, request, null);
    }

    @PutMapping(value = "/users/{userId}", produces = MediaType.APPLICATION_JSON_VALUE)
    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    public ResponseEntity<UserResponseDto> updateUser(@PathVariable Long userId, @Valid @RequestBody UpdateUserRequest request, java.security.Principal principal) {
        log.debug("PUT /api/admin/users/{} requested", userId);
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        if (!isEmailDomainAllowed(request.email())) {
            log.warn("User update rejected: email domain not in whitelist: {}", PiiLogSanitizer.mask(request.email()));
            return ResponseEntity.badRequest().build();
        }

        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.email() != null) {
            user.setEmail(request.email().trim());
        }

        if (request.roles() != null) {
            boolean currentlyIsAdmin = user.isEnabled() && user.getRoles().stream()
                    .anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getName()) || "ADMIN".equalsIgnoreCase(r.getName()));
            boolean willBeAdmin = request.roles().stream()
                    .anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r) || "ADMIN".equalsIgnoreCase(r));

            if (currentlyIsAdmin && !willBeAdmin && countEnabledAdmins() <= 1) {
                log.warn("Cannot demote the last active admin user: {}", PiiLogSanitizer.mask(user.getUsername()));
                return ResponseEntity.status(HttpStatus.CONFLICT).build();
            }

            Set<RoleEntity> roles = request.roles().stream()
                    .map(roleName -> roleRepository.findByName(roleName)
                            .orElseGet(() -> roleRepository.save(new RoleEntity(roleName, "Role " + roleName))))
                    .collect(Collectors.toSet());
            user.setRoles(roles);
        }

        UserEntity updatedUser = userRepository.save(user);
        log.info("User updated successfully: {}", PiiLogSanitizer.mask(updatedUser.getUsername()));
        audit(principal, "USER_UPDATED", updatedUser.getUsername(), "Updated user " + updatedUser.getUsername());
        return ResponseEntity.ok(toDto(updatedUser));
    }

    public ResponseEntity<UserResponseDto> updateUserRoles(Long userId, Set<String> roleNames) {
        return updateUserRoles(userId, roleNames, null);
    }

    @PutMapping("/users/{userId}/roles")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponseDto> updateUserRoles(@PathVariable Long userId, @RequestBody Set<String> roleNames, java.security.Principal principal) {
        log.debug("PUT /api/admin/users/{}/roles requested", userId);
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        boolean currentlyIsAdmin = user.isEnabled() && user.getRoles().stream()
                .anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getName()) || "ADMIN".equalsIgnoreCase(r.getName()));
        boolean willBeAdmin = roleNames.stream()
                .anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r) || "ADMIN".equalsIgnoreCase(r));

        if (currentlyIsAdmin && !willBeAdmin && countEnabledAdmins() <= 1) {
            log.warn("Cannot demote the last active admin user: {}", PiiLogSanitizer.mask(user.getUsername()));
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        Set<RoleEntity> roles = roleNames.stream()
                .map(roleName -> roleRepository.findByName(roleName)
                        .orElseThrow(() -> new IllegalArgumentException("Role not found: " + roleName)))
                .collect(Collectors.toSet());

        user.setRoles(roles);
        UserEntity updatedUser = userRepository.save(user);
        log.info("Roles updated successfully for user: {}", PiiLogSanitizer.mask(updatedUser.getUsername()));
        audit(principal, "USER_ROLES_UPDATED", updatedUser.getUsername(), "Updated roles for " + updatedUser.getUsername() + " to " + roleNames);
        return ResponseEntity.ok(toDto(updatedUser));
    }

    public ResponseEntity<UserResponseDto> updateUserStatus(Long userId, boolean enabled) {
        return updateUserStatus(userId, enabled, null);
    }

    @PutMapping("/users/{userId}/status")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<UserResponseDto> updateUserStatus(@PathVariable Long userId, @RequestParam boolean enabled, java.security.Principal principal) {
        log.debug("PUT /api/admin/users/{}/status requested with enabled={}", userId, enabled);
        UserEntity user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        boolean isAdmin = user.getRoles().stream()
                .anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getName()) || "ADMIN".equalsIgnoreCase(r.getName()));

        if (!enabled && user.isEnabled() && isAdmin && countEnabledAdmins() <= 1) {
            log.warn("Cannot disable the last active admin user: {}", PiiLogSanitizer.mask(user.getUsername()));
            return ResponseEntity.status(HttpStatus.CONFLICT).build();
        }

        user.setEnabled(enabled);
        UserEntity updatedUser = userRepository.save(user);
        log.info("User status updated for {}: enabled={}", PiiLogSanitizer.mask(updatedUser.getUsername()), enabled);
        audit(principal, "USER_STATUS_UPDATED", updatedUser.getUsername(), "Updated enabled status for " + updatedUser.getUsername() + " to " + enabled);
        return ResponseEntity.ok(toDto(updatedUser));
    }

    @GetMapping("/roles")
    @PreAuthorize("hasRole('ADMIN') or hasRole('MANAGER')")
    public ResponseEntity<List<RoleEntity>> getAllRoles() {
        log.debug("GET /api/admin/roles requested");
        return ResponseEntity.ok(roleRepository.findAll());
    }

    private void audit(java.security.Principal principal, String action, String entityId, String details) {
        if (auditService != null) {
            String actor = principal != null ? principal.getName() : "system";
            auditService.logEvent(actor, action, "USER", entityId, details);
        }
    }

    private long countEnabledAdmins() {
        return userRepository.findAll().stream()
                .filter(UserEntity::isEnabled)
                .filter(u -> u.getRoles().stream().anyMatch(r -> "ROLE_ADMIN".equalsIgnoreCase(r.getName()) || "ADMIN".equalsIgnoreCase(r.getName())))
                .count();
    }

    private boolean isEmailDomainAllowed(String email) {
        if (email == null || email.isBlank()) {
            return true;
        }
        List<String> allowedDomains = brandingProperties != null
                ? brandingProperties.getUsers().getAllowedEmailDomains()
                : List.of();
        if (allowedDomains == null || allowedDomains.isEmpty()) {
            return true;
        }
        String trimmed = email.trim();
        int atIndex = trimmed.lastIndexOf('@');
        if (atIndex < 0 || atIndex == trimmed.length() - 1) {
            return true;
        }
        String domain = trimmed.substring(atIndex + 1).toLowerCase(java.util.Locale.ROOT);
        return allowedDomains.stream()
                .map(String::trim)
                .map(d -> d.toLowerCase(java.util.Locale.ROOT))
                .anyMatch(d -> d.equals(domain));
    }

    private UserResponseDto toDto(UserEntity user) {
        Set<String> roleNames = user.getRoles().stream()
                .map(RoleEntity::getName)
                .collect(Collectors.toSet());
        return new UserResponseDto(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.isEnabled(),
                roleNames,
                user.getCreatedAt().toString()
        );
    }

    public record CreateUserRequest(
            @NotBlank(message = "Username is mandatory")
            @Size(max = 100, message = "Username must not exceed 100 characters")
            @Pattern(regexp = "^[A-Za-z0-9._@\\-+]{1,100}$", message = "Username contains invalid characters")
            String username,
            @NotBlank(message = "Password is mandatory")
            @Size(min = 8, message = "Password must be at least 8 characters long")
            String password,
            String fullName,
            String email,
            Set<String> roles
    ) {}

    public record UpdateUserRequest(
            String fullName,
            String email,
            Set<String> roles
    ) {}

    public record UserResponseDto(
            Long id,
            @PiiData(type = PiiType.EMAIL, strategy = MaskStrategy.PARTIAL)
            String username,
            String fullName,
            String email,
            boolean enabled,
            Set<String> roles,
            String createdAt
    ) {}
}
