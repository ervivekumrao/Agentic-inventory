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

import org.flywaydb.core.Flyway;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.config.BeanDefinition;
import org.springframework.beans.factory.config.BeanFactoryPostProcessor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import javax.sql.DataSource;
import java.sql.Connection;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

@Configuration
public class FlywayMigrationConfig {

    private static final Logger log = LoggerFactory.getLogger(FlywayMigrationConfig.class);

    @Bean
    public static BeanFactoryPostProcessor flywayEntityManagerFactoryDependsOnPostProcessor() {
        return beanFactory -> {
            if (beanFactory.containsBeanDefinition("flyway")
                    && beanFactory.containsBeanDefinition("entityManagerFactory")) {
                BeanDefinition def = beanFactory.getBeanDefinition("entityManagerFactory");
                String[] existing = def.getDependsOn();
                List<String> deps = existing != null ? new ArrayList<>(Arrays.asList(existing)) : new ArrayList<>();
                if (!deps.contains("flyway")) {
                    deps.add("flyway");
                    def.setDependsOn(deps.toArray(new String[0]));
                }
            }
        };
    }

    @Bean
    @ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true", matchIfMissing = true)
    public Flyway flyway(
            DataSource dataSource,
            @Value("${spring.flyway.locations:}") String locationsProp,
            @Value("${spring.flyway.schemas:}") String schemasProp,
            @Value("${spring.flyway.baseline-on-migrate:true}") boolean baselineOnMigrate,
            @Value("${spring.flyway.baseline-version:0}") String baselineVersion,
            @Value("${spring.flyway.out-of-order:false}") boolean outOfOrder) {

        String vendor = resolveVendorName(dataSource);
        List<String> locationList = new ArrayList<>();
        locationList.add("classpath:db/migration/common");
        locationList.add("classpath:db/migration/" + vendor);
        if ("h2".equals(vendor)) {
            locationList.add("classpath:db/migration/postgresql");
        }

        String[] schemas = Arrays.stream(schemasProp.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toArray(String[]::new);

        log.info("Executing Flyway database migrations for vendor '{}' from locations: {}{}",
                vendor, locationList, schemas.length > 0 ? " (schemas=" + Arrays.toString(schemas) + ")" : "");
        var config = Flyway.configure()
                .dataSource(dataSource)
                .baselineOnMigrate(baselineOnMigrate)
                .baselineVersion(baselineVersion)
                .outOfOrder(outOfOrder)
                .locations(locationList.toArray(new String[0]));
        if (schemas.length > 0) {
            config.schemas(schemas);
        }
        Flyway flyway = config.load();
        flyway.migrate();
        log.info("Flyway database migrations applied successfully.");
        return flyway;
    }

    private String resolveVendorName(DataSource dataSource) {
        try (Connection conn = dataSource.getConnection()) {
            String name = conn.getMetaData().getDatabaseProductName().toLowerCase();
            if (name.contains("postgres")) return "postgresql";
            if (name.contains("mariadb") || name.contains("mysql")) return "mysql";
            if (name.contains("sql server") || name.contains("microsoft")) return "sqlserver";
            if (name.contains("oracle")) return "oracle";
            if (name.contains("db2")) return "db2";
            if (name.contains("h2")) return "h2";
        } catch (Exception e) {
            log.warn("Could not detect database vendor from DataSource: {}", e.getMessage());
        }
        return "postgresql";
    }
}
