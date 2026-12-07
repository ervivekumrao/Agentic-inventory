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

package com.ai.inventory.config;

import com.ai.inventory.model.RoleEntity;
import com.ai.inventory.model.UserEntity;
import com.ai.inventory.repository.RoleRepository;
import com.ai.inventory.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SecurityDataInitializerTest {

    private RoleRepository roleRepository;
    private UserRepository userRepository;
    private PasswordEncoder passwordEncoder;
    private Environment environment;
    private SecurityDataInitializer initializer;

    @BeforeEach
    void setUp() {
        roleRepository = mock(RoleRepository.class);
        userRepository = mock(UserRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        environment = mock(Environment.class);
        initializer = new SecurityDataInitializer();

        when(passwordEncoder.encode(any())).thenAnswer(invocation -> "encoded_" + invocation.getArgument(0));
        when(roleRepository.findByName(anyString())).thenAnswer(invocation ->
                Optional.of(new RoleEntity(invocation.getArgument(0), "Description")));
    }

    @Test
    void initializeSecurityData_seedsUsersWithConfiguredEmailDomain() throws Exception {
        BrandingProperties brandingProperties = new BrandingProperties();
        brandingProperties.getSeed().setEmailDomain("acme.example");

        when(userRepository.existsByUsername(anyString())).thenReturn(false);

        CommandLineRunner runner = initializer.initializeSecurityData(
                roleRepository, userRepository, passwordEncoder, environment, brandingProperties
        );
        runner.run();

        verify(userRepository, times(4)).save(argThat(user -> {
            assertThat(user.getEmail()).endsWith("@acme.example");
            return true;
        }));
    }

    @Test
    void initializeSecurityData_seedsUsersWithoutEmail_whenSeedDomainIsEmpty() throws Exception {
        BrandingProperties brandingProperties = new BrandingProperties();
        brandingProperties.getSeed().setEmailDomain("");

        when(userRepository.existsByUsername(anyString())).thenReturn(false);

        CommandLineRunner runner = initializer.initializeSecurityData(
                roleRepository, userRepository, passwordEncoder, environment, brandingProperties
        );
        runner.run();

        verify(userRepository, times(4)).save(argThat(user -> {
            assertThat(user.getEmail()).isNull();
            return true;
        }));
    }

    @Test
    void initializeSecurityData_skipsExistingUsers() throws Exception {
        BrandingProperties brandingProperties = new BrandingProperties();
        brandingProperties.getSeed().setEmailDomain("acme.example");

        when(userRepository.existsByUsername(eq("admin"))).thenReturn(true);
        when(userRepository.existsByUsername(eq("manager"))).thenReturn(false);

        CommandLineRunner runner = initializer.initializeSecurityData(
                roleRepository, userRepository, passwordEncoder, environment, brandingProperties
        );
        runner.run();

        verify(userRepository, times(3)).save(any(UserEntity.class));
    }
}
