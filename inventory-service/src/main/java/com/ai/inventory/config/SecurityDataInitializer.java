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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Set;

/**
 * Initializes essential security roles and baseline administrative user accounts
 * required for system authentication and authorization at startup.
 */
@Configuration
public class SecurityDataInitializer {

    private static final Logger log = LoggerFactory.getLogger(SecurityDataInitializer.class);

    @Value("${app.security.default-admin-password:admin123}")
    private String adminDefaultPassword = "admin123";

    @Value("${app.security.default-manager-password:manager123}")
    private String managerDefaultPassword = "manager123";

    @Value("${app.security.default-operator-password:operator123}")
    private String operatorDefaultPassword = "operator123";

    @Value("${app.security.default-viewer-password:viewer123}")
    private String viewerDefaultPassword = "viewer123";

    @Bean
    public CommandLineRunner initializeSecurityData(
            @org.springframework.context.annotation.Lazy RoleRepository roleRepository,
            @org.springframework.context.annotation.Lazy UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Environment environment,
            @org.springframework.beans.factory.annotation.Autowired(required = false) BrandingProperties brandingProperties) {
        return args -> {
            boolean isProd = environment != null && environment.acceptsProfiles(Profiles.of("prod"));

            if (!isProd && ("admin123".equals(adminDefaultPassword) || "manager123".equals(managerDefaultPassword)
                    || "operator123".equals(operatorDefaultPassword) || "viewer123".equals(viewerDefaultPassword))) {
                log.warn("⚠️ SECURITY WARNING: Default user credentials are active (admin/admin123, manager/manager123, operator/operator123, viewer/viewer123). Please override via environment variables APP_SECURITY_DEFAULT_ADMIN_PASSWORD, APP_SECURITY_DEFAULT_MANAGER_PASSWORD, APP_SECURITY_DEFAULT_OPERATOR_PASSWORD, APP_SECURITY_DEFAULT_VIEWER_PASSWORD before production deployment.");
            }

            // 1. Seed Roles
            String[] roles = {"ROLE_ADMIN", "ROLE_MANAGER", "ROLE_ENTRY_OPERATOR", "ROLE_USER"};
            for (String roleName : roles) {
                if (roleRepository.findByName(roleName).isEmpty()) {
                    roleRepository.save(new RoleEntity(roleName, "Default " + roleName));
                }
            }

            // 2. Seed Baseline Users (in prod, only seed accounts that have explicit non-blank passwords)
            seedUserIfNeeded(userRepository, roleRepository, passwordEncoder, brandingProperties, "admin", adminDefaultPassword, "ROLE_ADMIN", isProd);
            seedUserIfNeeded(userRepository, roleRepository, passwordEncoder, brandingProperties, "manager", managerDefaultPassword, "ROLE_MANAGER", isProd);
            seedUserIfNeeded(userRepository, roleRepository, passwordEncoder, brandingProperties, "operator", operatorDefaultPassword, "ROLE_ENTRY_OPERATOR", isProd);
            seedUserIfNeeded(userRepository, roleRepository, passwordEncoder, brandingProperties, "viewer", viewerDefaultPassword, "ROLE_USER", isProd);

            log.info("🔐 Security roles and default user accounts check complete.");
        };
    }

    private void seedUserIfNeeded(
            UserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            BrandingProperties brandingProperties,
            String username,
            String rawPassword,
            String roleName,
            boolean isProd) {
        if (isProd && (rawPassword == null || rawPassword.isBlank())) {
            log.info("Skipping baseline user '{}' seeding in prod profile because no explicit password was provided.", username);
            return;
        }
        if (rawPassword == null || rawPassword.isBlank()) {
            return;
        }
        if (!userRepository.existsByUsername(username)) {
            UserEntity user = new UserEntity(username, passwordEncoder.encode(rawPassword));
            user.setRoles(Set.of(roleRepository.findByName(roleName).orElseThrow()));
            if (brandingProperties != null) {
                String seedDomain = brandingProperties.getSeed().getEmailDomain();
                if (seedDomain != null && !seedDomain.isBlank()) {
                    user.setEmail(username.toLowerCase() + "@" + seedDomain.trim().toLowerCase());
                }
            }
            userRepository.save(user);
        }
    }
}
