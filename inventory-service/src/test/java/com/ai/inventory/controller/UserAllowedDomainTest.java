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

import com.ai.inventory.config.BrandingProperties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserAllowedDomainTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BrandingProperties brandingProperties;

    @Test
    @WithMockUser(roles = "ADMIN")
    void createUser_rejectsEmail_whenNotInAllowedDomains() throws Exception {
        BrandingProperties.UsersProperties usersProps = new BrandingProperties.UsersProperties();
        usersProps.setAllowedEmailDomains(List.of("acme.com", "example.com"));
        given(brandingProperties.getUsers()).willReturn(usersProps);

        String requestBody = "{\"username\":\"newuser\",\"password\":\"StrongPass#2026\",\"email\":\"user@unauthorized.com\"}";

        mockMvc.perform(post("/api/v1/admin/users")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(roles = "ADMIN")
    void createUser_acceptsEmail_whenInAllowedDomains() throws Exception {
        BrandingProperties.UsersProperties usersProps = new BrandingProperties.UsersProperties();
        usersProps.setAllowedEmailDomains(List.of("acme.com", "example.com"));
        given(brandingProperties.getUsers()).willReturn(usersProps);

        String requestBody = "{\"username\":\"newuser2\",\"password\":\"StrongPass#2026\",\"email\":\"user@acme.com\"}";

        mockMvc.perform(post("/api/v1/admin/users")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated());
    }
}
