/*
 * Copyright 2026 Ritense BV, the Netherlands.
 *
 * Licensed under EUPL, Version 1.2 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * https://joinup.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" basis,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

dockerCompose {
    setProjectName("audit-plugin")
    isRequiredBy(project.tasks.test)

    tasks.test {
        useComposeFiles.addAll("$rootDir/docker-resources/docker-compose-base-test.yml", "docker-compose-override.yml")
    }
}

val kotlinLoggingVersion: String by project
val mockitoKotlinVersion: String by project
val cloudEventsCoreVersion: String by project
val valtimoVersion: String by project
val operatonVersion: String by project

dependencies {
    compileOnly("com.ritense.valtimo:contract")
    compileOnly("com.ritense.valtimo:plugin")
    compileOnly("com.ritense.valtimo:outbox")
    compileOnly("org.operaton.bpm:operaton-engine:$operatonVersion")
    compileOnly("org.springframework.boot:spring-boot-autoconfigure")
    compileOnly("org.springframework.boot:spring-boot-starter-webmvc")
    compileOnly("org.springframework.boot:spring-boot-starter-security")
    compileOnly("com.ritense.valtimo:core")
    compileOnly("com.ritense.valtimo:case")
    compileOnly("com.ritense.valtimo:building-block")
    compileOnly("com.ritense.valtimo:process-link")
    compileOnly("com.ritense.valtimo:process-document")
    compileOnly("com.ritense.valtimo:form")
    compileOnly("com.ritense.valtimo:form-flow")
    compileOnly("org.springframework.boot:spring-boot-starter-data-jpa")
    compileOnly("tools.jackson.module:jackson-module-kotlin")
    compileOnly("io.micrometer:micrometer-core")
    compileOnly("io.github.oshai:kotlin-logging:$kotlinLoggingVersion")

    // Testing
    testImplementation("com.ritense.valtimo:valtimo-dependencies")
    testImplementation("com.ritense.valtimo:local-mail")
    testImplementation("com.ritense.valtimo:test-utils-common")
    testImplementation("com.ritense.valtimo:outbox")
    testImplementation("io.cloudevents:cloudevents-core:$cloudEventsCoreVersion")
    testImplementation("org.operaton.bpm:operaton-engine:$operatonVersion")
    testImplementation("io.github.oshai:kotlin-logging:$kotlinLoggingVersion")
    testImplementation("io.micrometer:micrometer-core")

    testImplementation("org.springframework.boot:spring-boot-starter-webmvc")
    testImplementation("org.springframework.boot:spring-boot-starter-security")
    testImplementation("org.springframework.boot:spring-boot-starter-security-oauth2-resource-server")
    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.springframework.boot:spring-boot-webmvc-test")
    testImplementation("org.springframework.security:spring-security-test")

    testImplementation("org.mockito:mockito-core")
    testImplementation("org.mockito.kotlin:mockito-kotlin:$mockitoKotlinVersion")

    testImplementation("org.postgresql:postgresql")

    testImplementation("org.jetbrains.kotlin:kotlin-test")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit5")
}

apply(from = "gradle/publishing.gradle")
