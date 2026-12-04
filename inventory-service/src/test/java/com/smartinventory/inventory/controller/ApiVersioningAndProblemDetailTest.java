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

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:api_v1_contract_db;DB_CLOSE_DELAY=-1;MODE=PostgreSQL",
        "spring.sql.init.mode=never",
        "spring.kafka.listener.auto-startup=false"
})
@AutoConfigureMockMvc
class ApiVersioningAndProblemDetailTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Test
    @WithMockUser(roles = "ADMIN")
    void v1EndpointHasNoDeprecationHeader_whileLegacyApiAliasEmitsDeprecationAndLinkHeaders() throws Exception {
        mockMvc.perform(get("/api/v1/inventory"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Deprecation"));

        mockMvc.perform(get("/api/inventory"))
                .andExpect(status().isOk())
                .andExpect(header().string("Deprecation", "true"))
                .andExpect(header().exists("Sunset"))
                .andExpect(header().string("Link", "</api/v1/inventory>; rel=\"successor-version\""));
    }

    @Test
    @WithMockUser(roles = "MANAGER")
    void validationAndDomainErrors_returnRfc7807ProblemJson() throws Exception {
        // Bean validation failure -> application/problem+json
        mockMvc.perform(post("/api/v1/inventory")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"quantity\":-5}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:smartinventory:problem:validation-error"))
                .andExpect(jsonPath("$.title").value("Validation Failed"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists())
                .andExpect(jsonPath("$.errors").isMap());

        // IllegalArgumentException -> application/problem+json
        mockMvc.perform(post("/api/v1/inventory/NONEXISTENT-999/adjust")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"quantityChange\":1,\"transactionType\":\"ADJUSTMENT\",\"referenceId\":\"TEST\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.type").value("urn:smartinventory:problem:bad-request"))
                .andExpect(jsonPath("$.title").value("Bad Request"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.detail").exists());
    }

    @Test
    void openApiV1Spec_matchesContractSnapshot_andExportsArtifact() throws Exception {
        MvcResult result = mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn();

        String rawSpec = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode root = objectMapper.readTree(rawSpec);
        assertThat(root.has("openapi")).isTrue();
        JsonNode pathsNode = root.get("paths");
        assertThat(pathsNode).isNotNull();

        // Export OpenAPI spec artifact for CI publication
        Path artifactDir = Path.of("build", "openapi");
        Files.createDirectories(artifactDir);
        Files.writeString(
                artifactDir.resolve("openapi.json"),
                objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(root),
                StandardCharsets.UTF_8
        );

        Set<String> actualV1Operations = new TreeSet<>();
        Iterator<String> pathNames = pathsNode.fieldNames();
        while (pathNames.hasNext()) {
            String path = pathNames.next();
            if (path.startsWith("/api/v1/")) {
                JsonNode methods = pathsNode.get(path);
                Iterator<String> methodNames = methods.fieldNames();
                while (methodNames.hasNext()) {
                    String method = methodNames.next().toUpperCase();
                    if (List.of("GET", "POST", "PUT", "DELETE", "PATCH").contains(method)) {
                        actualV1Operations.add(method + " " + path);
                    }
                }
            }
        }

        String snapshotText = new String(
                new ClassPathResource("openapi-v1-contract.txt").getInputStream().readAllBytes(),
                StandardCharsets.UTF_8
        );
        Set<String> expectedV1Operations = new TreeSet<>();
        for (String line : snapshotText.split("\\R")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                expectedV1Operations.add(trimmed);
            }
        }

        assertThat(actualV1Operations)
                .as("OpenAPI /api/v1 operations must match the committed contract snapshot")
                .containsExactlyInAnyOrderElementsOf(expectedV1Operations);
    }
}
