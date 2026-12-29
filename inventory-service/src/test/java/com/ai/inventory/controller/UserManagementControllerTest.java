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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserManagementControllerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private RoleRepository roleRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserManagementController controller;

    @BeforeEach
    void setUp() {
        controller = new UserManagementController(userRepository, roleRepository, passwordEncoder, new com.ai.inventory.config.BrandingProperties());
    }

    @Test
    void testCreateUser_StoresCleanUsernameWithoutHtmlEscaping() {
        String inputUsername = "user&special";
        when(userRepository.existsByUsername(inputUsername)).thenReturn(false);
        when(passwordEncoder.encode("secretPassword123")).thenReturn("encodedPassword");

        UserEntity savedEntity = new UserEntity(inputUsername, "encodedPassword");
        savedEntity.setId(1L);
        when(userRepository.save(any(UserEntity.class))).thenReturn(savedEntity);

        UserManagementController.CreateUserRequest request =
                new UserManagementController.CreateUserRequest(inputUsername, "secretPassword123", "Special User", "user@special.com", Collections.emptySet());

        ResponseEntity<UserManagementController.UserResponseDto> response = controller.createUser(request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("user&special", response.getBody().username());
    }

    @Test
    void testUpdateUserRoles_BlocksDemotingLastAdmin() {
        UserEntity adminUser = new UserEntity("adminUser", "encodedPass");
        adminUser.setId(1L);
        adminUser.setEnabled(true);
        RoleEntity adminRole = new RoleEntity("ROLE_ADMIN", "Administrator");
        adminUser.setRoles(Set.of(adminRole));

        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(userRepository.findAll()).thenReturn(List.of(adminUser));

        ResponseEntity<UserManagementController.UserResponseDto> response =
                controller.updateUserRoles(1L, Set.of("ROLE_VIEWER"));

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testUpdateUserStatus_BlocksDisablingLastAdmin() {
        UserEntity adminUser = new UserEntity("adminUser", "encodedPass");
        adminUser.setId(1L);
        adminUser.setEnabled(true);
        RoleEntity adminRole = new RoleEntity("ROLE_ADMIN", "Administrator");
        adminUser.setRoles(Set.of(adminRole));

        when(userRepository.findById(1L)).thenReturn(Optional.of(adminUser));
        when(userRepository.findAll()).thenReturn(List.of(adminUser));

        ResponseEntity<UserManagementController.UserResponseDto> response =
                controller.updateUserStatus(1L, false);

        assertEquals(HttpStatus.CONFLICT, response.getStatusCode());
        verify(userRepository, never()).save(any());
    }

    @Test
    void testCreateUser_RejectsWeakPasswords() {
        UserManagementController.CreateUserRequest shortReq =
                new UserManagementController.CreateUserRequest("newuser", "short123", "New User", "new@example.com", Collections.emptySet());
        assertEquals(HttpStatus.BAD_REQUEST, controller.createUser(shortReq).getStatusCode());

        UserManagementController.CreateUserRequest commonReq =
                new UserManagementController.CreateUserRequest("newuser", "password123", "New User", "new@example.com", Collections.emptySet());
        assertEquals(HttpStatus.BAD_REQUEST, controller.createUser(commonReq).getStatusCode());

        verify(userRepository, never()).save(any());
    }
}
