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

package com.smartinventory.inventory.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class UiBundleStartupCheck implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(UiBundleStartupCheck.class);

    @Override
    public void run(ApplicationArguments args) {
        checkUiBundlePresent();
    }

    public boolean checkUiBundlePresent() {
        ClassPathResource indexResource = new ClassPathResource("static/index.html");
        if (!indexResource.exists()) {
            log.error("==========================================================================");
            log.error("❌ FRONTEND WEB UI BUNDLE MISSING: static/index.html was not found on the classpath!");
            log.error("   The backend will serve a 404 or blank page for root Web UI requests.");
            log.error("   To fix, run: cd web-ui && npm ci && npm run build");
            log.error("   Or run Vite local development server at: http://localhost:5173");
            log.error("==========================================================================");
            return false;
        } else {
            log.info("✅ Frontend Web UI bundle verified at classpath:/static/index.html");
            return true;
        }
    }
}
