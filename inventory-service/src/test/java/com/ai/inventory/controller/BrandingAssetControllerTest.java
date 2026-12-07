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
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BrandingAssetControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private BrandingProperties brandingProperties;

    @Test
    void getBrandingAsset_pathTraversal_returns4xxError() throws Exception {
        mockMvc.perform(get("/branding/../etc/passwd"))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void getBrandingAsset_unallowedFilename_returns404() throws Exception {
        mockMvc.perform(get("/branding/unauthorized.exe"))
                .andExpect(status().isNotFound());
    }

    @Test
    void getBrandingAsset_fallbackRedirect_whenLogoDirNotSet() throws Exception {
        given(brandingProperties.getLogoDir()).willReturn("");

        mockMvc.perform(get("/branding/logo-symbol.svg"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/assets/logo/logo-symbol.svg"));
    }

    @Test
    void getBrandingAsset_servesValidCustomSvg_withSecurityHeaders(@TempDir Path tempDir) throws Exception {
        File customLogo = tempDir.resolve("logo-symbol.svg").toFile();
        Files.writeString(customLogo.toPath(), "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect/></svg>");

        given(brandingProperties.getLogoDir()).willReturn(tempDir.toString());

        mockMvc.perform(get("/branding/logo-symbol.svg"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/svg+xml"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'; style-src 'unsafe-inline'; sandbox"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void getBrandingAsset_rejectsSvgWithScript(@TempDir Path tempDir) throws Exception {
        File unsafeLogo = tempDir.resolve("logo-symbol.svg").toFile();
        Files.writeString(unsafeLogo.toPath(), "<svg><script>alert(1)</script></svg>");

        given(brandingProperties.getLogoDir()).willReturn(tempDir.toString());

        mockMvc.perform(get("/branding/logo-symbol.svg"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/assets/logo/logo-symbol.svg"));
    }
}
