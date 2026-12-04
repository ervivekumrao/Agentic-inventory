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

import com.smartinventory.inventory.db.DatabaseType;
import com.smartinventory.inventory.db.DbCapabilities;
import com.smartinventory.inventory.db.DbCapabilityProbe;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.orm.jpa.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Map;

@Configuration
public class HibernateDialectCustomizerConfig {

    private static final Logger log = LoggerFactory.getLogger(HibernateDialectCustomizerConfig.class);

    @Bean
    public HibernatePropertiesCustomizer hibernateDialectCustomizer(DbCapabilityProbe capabilityProbe) {
        return (Map<String, Object> hibernateProperties) -> {
            Object explicitDialect = hibernateProperties.get("hibernate.dialect");
            if (explicitDialect == null || explicitDialect.toString().isBlank()) {
                DbCapabilities caps = capabilityProbe.probeMetadata();
                if (caps == null) {
                    caps = capabilityProbe.probeCapabilities();
                }
                DatabaseType dbType = caps.dialectType();
                String product = caps.product() != null ? caps.product().toLowerCase() : "";
                String derivedDialect;
                if (product.contains("h2")) {
                    derivedDialect = "org.hibernate.dialect.H2Dialect";
                } else if (product.contains("mariadb")) {
                    derivedDialect = "org.hibernate.dialect.MariaDBDialect";
                } else {
                    derivedDialect = dbType.getHibernateDialect();
                }
                hibernateProperties.put("hibernate.dialect", derivedDialect);
                log.info("Derived Hibernate dialect [{}] from probed database product [{}], type [{}]", derivedDialect, caps.product(), dbType);
            } else {
                log.info("Using explicitly configured Hibernate dialect [{}]", explicitDialect);
            }
        };
    }
}
