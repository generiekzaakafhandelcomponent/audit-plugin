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

package com.ritense.valtimoplugins.audit

import com.ritense.valtimo.contract.security.config.HttpConfigurerConfigurationException
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import com.ritense.valtimoplugins.audit.activity.ValtimoActivities
import com.ritense.valtimoplugins.audit.autoconfiguration.AuditAutoConfiguration
import com.ritense.valtimoplugins.audit.contract.auditlog.AuditlogContract
import com.ritense.valtimoplugins.audit.request.AuditEmissionExecutor
import com.ritense.valtimoplugins.audit.service.AuditLookup
import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.context.annotation.Bean
import org.springframework.core.annotation.Order
import org.springframework.http.HttpMethod
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher.pathPattern

@SpringBootApplication
class TestApplication {
    @Bean
    fun testController(): TestController = TestController()

    /** Renders events on the request thread, so a test sees the event as soon as the request returns. */
    @Bean(AuditAutoConfiguration.EMISSION_EXECUTOR)
    fun auditEmissionExecutor(): AuditEmissionExecutor =
        object : AuditEmissionExecutor() {
            override fun execute(command: Runnable) = command.run()
        }

    @Bean
    fun testZaakNummer(): TestZaakNummer = TestZaakNummer()

    @Bean
    fun testCustomerContract(
        base: AuditlogContract,
        activities: ValtimoActivities,
        lookup: AuditLookup,
        zaakNummer: TestZaakNummer,
    ): TestCustomerContract = TestCustomerContract(base, activities, lookup, zaakNummer)

    @Bean
    @Order(100)
    fun testHttpSecurityConfigurer(): HttpSecurityConfigurer =
        HttpSecurityConfigurer { http: HttpSecurity ->
            try {
                http.authorizeHttpRequests { requests ->
                    requests
                        .requestMatchers(pathPattern(HttpMethod.GET, "$BASE/admin/{documentId}"))
                        .hasAuthority("ROLE_ADMIN")
                        .requestMatchers(pathPattern("$BASE/**"))
                        .authenticated()
                }
            } catch (e: Exception) {
                throw HttpConfigurerConfigurationException(e)
            }
        }

    companion object {
        const val BASE = "/api/test/audit"
    }
}

fun main(args: Array<String>) {
    runApplication<TestApplication>(*args)
}
