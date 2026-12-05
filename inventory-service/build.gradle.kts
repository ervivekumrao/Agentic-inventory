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

import com.google.protobuf.gradle.*
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    id("com.google.protobuf")
    id("java")
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

springBoot {
    buildInfo {
        properties {
            name.set("Smart Inventory")
            additional.put(
                "buildNumber",
                providers.environmentVariable("GITHUB_RUN_NUMBER")
                    .orElse(providers.environmentVariable("BUILD_NUMBER"))
                    .orElse("local")
            )
            additional.put(
                "commit",
                providers.environmentVariable("GITHUB_SHA")
                    .map { it.take(8) }
                    .orElse("dev")
            )
        }
    }
}

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.spring.boot.starter.web)
    implementation(libs.spring.boot.starter.data.jpa)
    implementation("org.springframework.boot:spring-boot-starter-data-redis")
    implementation(libs.querydsl.sql)
    implementation(libs.spring.boot.starter.security)
    implementation("io.jsonwebtoken:jjwt-api:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-impl:0.12.6")
    runtimeOnly("io.jsonwebtoken:jjwt-jackson:0.12.6")
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.springdoc.openapi)
    implementation(libs.commons.lang3)
    implementation(libs.caffeine)
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.flywaydb:flyway-mysql")
    implementation("org.flywaydb:flyway-sqlserver")
    implementation("org.flywaydb:flyway-database-oracle")
    implementation("org.flywaydb:flyway-database-db2")
    implementation(libs.postgresql)
    implementation(libs.mysql)
    implementation(libs.mssql)
    compileOnly(libs.oracle)
    compileOnly(libs.db2)
    runtimeOnly(libs.h2)
    implementation(libs.hikaricp)
    implementation(libs.spring.kafka)
    implementation(libs.micrometer.prometheus)
    implementation(libs.micrometer.tracing.bridge.otel)
    implementation(libs.opentelemetry.exporter.otlp)
    implementation(libs.resilience4j.spring.boot3)
    implementation("org.springframework.boot:spring-boot-starter-aop")
    implementation(libs.logstash.logback.encoder)
    implementation(libs.spring.boot.starter.actuator)
    implementation("net.javacrumbs.shedlock:shedlock-spring:5.16.0")
    implementation("net.javacrumbs.shedlock:shedlock-provider-jdbc-template:5.16.0")

    // gRPC & Protobuf
    implementation(libs.grpc.client.spring.boot.starter)
    implementation(libs.grpc.stub)
    implementation(libs.grpc.protobuf)
    implementation(libs.grpc.netty.shaded)
    implementation(libs.protobuf.java)
    implementation("javax.annotation:javax.annotation-api:1.3.2")

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.spring.kafka.test)
    testImplementation(libs.spring.security.test)
}

sourceSets {
    main {
        proto {
            srcDir("$rootDir/proto")
        }
    }
}

protobuf {
    protoc {
        artifact = "com.google.protobuf:protoc:3.25.5"
    }
    plugins {
        create("grpc") {
            artifact = "io.grpc:protoc-gen-grpc-java:1.69.0"
        }
    }
    generateProtoTasks {
        ofSourceSet("main").forEach {
            it.plugins {
                create("grpc")
            }
        }
    }
}

tasks.register<JavaExec>("runMigrationSeeder") {
    group = "application"
    description = "Runs the standalone Database Migration & Data Seeding Tool independently."
    classpath = sourceSets["main"].runtimeClasspath
    mainClass.set("com.smartinventory.inventory.tool.MigrationSeederTool")
    args = listOf("--config=config/seeder-migration.properties", "--mode=all")
}

tasks.register<Jar>("buildSeederJar") {
    group = "build"
    description = "Builds a standalone executable fat JAR for the Migration & Seeding Tool."
    archiveFileName.set("migration-seeder-tool.jar")
    destinationDirectory.set(file("${rootDir}/bin"))

    manifest {
        attributes(
            "Main-Class" to "com.smartinventory.inventory.tool.MigrationSeederTool"
        )
    }

    val runtimeClasspath = configurations.runtimeClasspath.get()
    from(sourceSets.main.get().output)
    from({
        runtimeClasspath.filter { it.name.endsWith(".jar") }.map { zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
    }

    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.named<Jar>("jar") {
    archiveClassifier.set("plain")
}

tasks.register<Exec>("buildWebUi") {
    group = "build"
    description = "Builds the modern React 19 SPA frontend from web-ui/ into inventory-service static resources."
    workingDir = file("${rootDir}/web-ui")

    inputs.dir(file("${rootDir}/web-ui/src"))
    inputs.file(file("${rootDir}/web-ui/package-lock.json"))
    inputs.file(file("${rootDir}/web-ui/vite.config.ts"))
    outputs.dir(file("src/main/resources/static"))

    if (org.gradle.internal.os.OperatingSystem.current().isWindows) {
        commandLine("cmd", "/c", "npm ci && npm run build")
    } else {
        commandLine("sh", "-c", "npm ci && npm run build")
    }
}

interface InjectedExecOps {
    @get:Inject
    val execOps: ExecOperations
}

tasks.register("testWebUi") {
    group = "verification"
    description = "Runs the web-ui Vitest unit test suite with coverage verification."
    val webUiDir = file("${rootDir}/web-ui")
    val injected = objects.newInstance<InjectedExecOps>()
    doLast {
        val output = ByteArrayOutputStream()
        val result = injected.execOps.exec {
            workingDir = webUiDir
            isIgnoreExitValue = true
            standardOutput = output
            errorOutput = output
            if (org.gradle.internal.os.OperatingSystem.current().isWindows) {
                commandLine("cmd", "/c", "npm ci && npm run type-check && npx vitest run --coverage")
            } else {
                commandLine("sh", "-c", "npm ci && npm run type-check && npx vitest run --coverage")
            }
        }
        val text = output.toString(Charsets.UTF_8)
        print(text)
        if (result.exitValue != 0) {
            throw GradleException("testWebUi failed (exit ${result.exitValue}):\n${text.takeLast(6000)}")
        }
    }
}

tasks.register("verifyWebUiBundle") {
    group = "verification"
    description = "Verifies that the compiled React SPA bundle index.html exists in static resources before packaging."
    doLast {
        val skipWebUi = project.hasProperty("skipWebUi")
        val indexHtml = file("src/main/resources/static/index.html")
        if (!indexHtml.exists()) {
            if (skipWebUi) {
                logger.warn("WARNING: Building inventory-service JAR without compiled Web UI bundle (-PskipWebUi active). Frontend index.html is missing!")
            } else {
                throw GradleException("Web UI bundle index.html was not found in src/main/resources/static/. Run 'npm ci && npm run build' in web-ui/ or pass -PskipWebUi to bypass.")
            }
        }
    }
}

tasks.named("processResources") {
    if (!project.hasProperty("skipWebUi")) {
        dependsOn("buildWebUi")
    }
}

tasks.named("bootJar") {
    dependsOn("verifyWebUiBundle")
}

tasks.named<JacocoCoverageVerification>("jacocoTestCoverageVerification") {
    dependsOn(tasks.named("test"))
    classDirectories.setFrom(
        files(classDirectories.files.map {
            fileTree(it) {
                include(
                    "com/smartinventory/inventory/service/**",
                    "com/smartinventory/inventory/controller/**",
                    "com/smartinventory/inventory/db/**"
                )
            }
        })
    )
    violationRules {
        rule {
            element = "BUNDLE"
            limit {
                counter = "LINE"
                value = "COVEREDRATIO"
                minimum = "0.70".toBigDecimal()
            }
        }
    }
}

tasks.named("check") {
    dependsOn("jacocoTestCoverageVerification")
}
