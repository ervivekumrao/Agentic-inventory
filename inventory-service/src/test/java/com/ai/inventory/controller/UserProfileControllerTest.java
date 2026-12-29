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

import com.ai.inventory.model.UserEntity;
import com.ai.inventory.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserProfileControllerTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserProfileController controller;
    private Authentication auth;
    private UserEntity user;

    @BeforeEach
    void setUp() {
        controller = new UserProfileController(userRepository, passwordEncoder, new com.ai.inventory.config.BrandingProperties());
        auth = new UsernamePasswordAuthenticationToken("john_doe", "password123", List.of(new SimpleGrantedAuthority("ROLE_USER")));
        user = new UserEntity("john_doe", "encodedPass", "John Doe", "john@example.com");
        user.setId(10L);
    }

    @Test
    @DisplayName("getProfile returns current user profile information")
    void testGetProfile() {
        when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));

        ResponseEntity<UserProfileController.UserProfileDto> response = controller.getProfile(auth);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("john_doe", response.getBody().username());
        assertEquals("John Doe", response.getBody().fullName());
        assertEquals("john@example.com", response.getBody().email());
    }

    @Test
    @DisplayName("updateProfile updates full name and email")
    void testUpdateProfile() {
        when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
        when(userRepository.save(any(UserEntity.class))).thenAnswer(i -> i.getArgument(0));

        UserProfileController.UpdateProfileRequest request =
                new UserProfileController.UpdateProfileRequest("Johnathan Doe", "john.doe@newdomain.com");

        ResponseEntity<UserProfileController.UserProfileDto> response = controller.updateProfile(auth, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertNotNull(response.getBody());
        assertEquals("Johnathan Doe", response.getBody().fullName());
        assertEquals("john.doe@newdomain.com", response.getBody().email());
    }

    @Test
    @DisplayName("changePassword succeeds when current password matches")
    void testChangePasswordSuccess() {
        when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("oldPassword123", "encodedPass")).thenReturn(true);
        when(passwordEncoder.encode("newPassword123")).thenReturn("newEncodedPass");

        UserProfileController.ChangePasswordRequest request =
                new UserProfileController.ChangePasswordRequest("oldPassword123", "newPassword123");

        ResponseEntity<Void> response = controller.changePassword(auth, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        verify(userRepository, times(1)).save(user);
        assertEquals("newEncodedPass", user.getPassword());
    }

    @Test
    @DisplayName("changePassword fails with BAD_REQUEST when current password mismatches")
    void testChangePasswordMismatch() {
        when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongPassword", "encodedPass")).thenReturn(false);

        UserProfileController.ChangePasswordRequest request =
                new UserProfileController.ChangePasswordRequest("wrongPassword", "newPassword123");

        ResponseEntity<Void> response = controller.changePassword(auth, request);

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        verify(userRepository, never()).save(user);
    }

    @Test
    @DisplayName("changePassword rejects weak or common passwords")
    void testChangePasswordRejectsWeakPassword() {
        when(userRepository.findByUsername("john_doe")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("oldPassword123", "encodedPass")).thenReturn(true);

        UserProfileController.ChangePasswordRequest shortReq =
                new UserProfileController.ChangePasswordRequest("oldPassword123", "short12");
        assertEquals(HttpStatus.BAD_REQUEST, controller.changePassword(auth, shortReq).getStatusCode());

        UserProfileController.ChangePasswordRequest commonReq =
                new UserProfileController.ChangePasswordRequest("oldPassword123", "password123");
        assertEquals(HttpStatus.BAD_REQUEST, controller.changePassword(auth, commonReq).getStatusCode());

        verify(userRepository, never()).save(any());
    }
}
