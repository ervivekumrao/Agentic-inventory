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

import com.smartinventory.inventory.model.RoleEntity;
import com.smartinventory.inventory.model.UserEntity;
import com.smartinventory.inventory.repository.UserRepository;
import com.smartinventory.inventory.security.pii.MaskStrategy;
import com.smartinventory.inventory.security.pii.PiiData;
import com.smartinventory.inventory.security.pii.PiiLogSanitizer;
import com.smartinventory.inventory.security.pii.PiiType;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping(value = {"/api/v1/user", "/api/user"}, produces = MediaType.APPLICATION_JSON_VALUE)
public class UserProfileController {

    private static final Logger log = LoggerFactory.getLogger(UserProfileController.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserProfileController(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @GetMapping("/profile")
    public ResponseEntity<UserProfileDto> getProfile(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        UserEntity user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(toDto(user));
    }

    @PutMapping(value = "/profile", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<UserProfileDto> updateProfile(
            Authentication authentication,
            @Valid @RequestBody UpdateProfileRequest request) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        UserEntity user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        if (request.fullName() != null) {
            user.setFullName(request.fullName().trim());
        }
        if (request.email() != null) {
            user.setEmail(request.email().trim());
        }

        UserEntity updated = userRepository.save(user);
        log.info("Profile updated for user: {}", PiiLogSanitizer.mask(updated.getUsername()));
        return ResponseEntity.ok(toDto(updated));
    }

    @PutMapping(value = "/profile/password", produces = MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Void> changePassword(
            Authentication authentication,
            @Valid @RequestBody ChangePasswordRequest request) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        }
        UserEntity user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.notFound().build();
        }

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            log.warn("Password change failed for user {}: current password mismatch", PiiLogSanitizer.mask(user.getUsername()));
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        log.info("Password changed successfully for user: {}", PiiLogSanitizer.mask(user.getUsername()));
        return ResponseEntity.ok().build();
    }

    private UserProfileDto toDto(UserEntity user) {
        Set<String> roleNames = user.getRoles().stream()
                .map(RoleEntity::getName)
                .collect(Collectors.toSet());
        return new UserProfileDto(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                user.getEmail(),
                user.isEnabled(),
                roleNames,
                user.getCreatedAt().toString()
        );
    }

    public record UpdateProfileRequest(
            @jakarta.validation.constraints.Size(max = 100, message = "Full name cannot exceed 100 characters")
            String fullName,

            @jakarta.validation.constraints.Email(message = "Email address must be valid")
            @jakarta.validation.constraints.Size(max = 100, message = "Email address cannot exceed 100 characters")
            String email
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is mandatory")
            String currentPassword,
            @NotBlank(message = "New password is mandatory")
            @Size(min = 8, message = "New password must be at least 8 characters long")
            String newPassword
    ) {}

    public record UserProfileDto(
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
