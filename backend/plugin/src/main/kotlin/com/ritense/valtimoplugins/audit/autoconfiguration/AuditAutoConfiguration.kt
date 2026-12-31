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

package com.ritense.valtimoplugins.audit.autoconfiguration

import com.ritense.outbox.OutboxService
import com.ritense.plugin.service.PluginService
import com.ritense.valtimo.contract.security.config.HttpSecurityConfigurer
import com.ritense.valtimoplugins.audit.contract.AuditContracts
import com.ritense.valtimoplugins.audit.plugin.AuditConfigurationCache
import com.ritense.valtimoplugins.audit.plugin.AuditPluginFactory
import com.ritense.valtimoplugins.audit.request.AuditEmissionExecutor
import com.ritense.valtimoplugins.audit.request.AuditEventPublisher
import com.ritense.valtimoplugins.audit.request.AuditHttpSecurityConfigurer
import com.ritense.valtimoplugins.audit.request.AuditMetrics
import com.ritense.valtimoplugins.audit.request.NoAuditMetrics
import com.ritense.valtimoplugins.audit.request.RequestEventFilter
import com.ritense.valtimoplugins.audit.request.RouteResolver
import jakarta.servlet.DispatcherType
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.boot.web.servlet.FilterRegistrationBean
import org.springframework.context.annotation.Bean
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.Executor

@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class AuditAutoConfiguration {
    @Bean
    @ConditionalOnMissingBean(AuditConfigurationCache::class)
    fun auditConfigurationCache(
        pluginService: PluginService,
        transactionManager: PlatformTransactionManager,
    ): AuditConfigurationCache = AuditConfigurationCache(pluginService, transactionManager)

    @Bean
    @ConditionalOnMissingBean(AuditPluginFactory::class)
    fun auditPluginFactory(pluginService: PluginService): AuditPluginFactory = AuditPluginFactory(pluginService)

    @Bean
    @ConditionalOnMissingBean(AuditEventPublisher::class)
    fun auditEventPublisher(
        outboxService: OutboxService,
        transactionManager: PlatformTransactionManager,
    ): AuditEventPublisher = AuditEventPublisher(outboxService, transactionManager)

    /** Renders and sends events after the response. Replace it by name, e.g. with one that runs inline in tests. */
    @Bean(EMISSION_EXECUTOR)
    @ConditionalOnMissingBean(name = [EMISSION_EXECUTOR])
    fun auditEmissionExecutor(): AuditEmissionExecutor = AuditEmissionExecutor()

    @Bean
    @ConditionalOnMissingBean(RouteResolver::class)
    fun auditRouteResolver(handlerMappings: ObjectProvider<RequestMappingHandlerMapping>): RouteResolver =
        RouteResolver(handlerMappings)

    @Bean
    fun auditRequestEventFilter(
        configurationCache: ObjectProvider<AuditConfigurationCache>,
        routeResolver: RouteResolver,
        objectMapper: ObjectMapper,
        contracts: ObjectProvider<AuditContracts>,
        publisher: ObjectProvider<AuditEventPublisher>,
        metrics: ObjectProvider<AuditMetrics>,
        @Qualifier(EMISSION_EXECUTOR) executor: AuditEmissionExecutor,
    ): RequestEventFilter =
        RequestEventFilter(
            active = { configurationCache.getObject().isActive() },
            routeResolver = routeResolver,
            objectMapper = objectMapper,
            contract = lazy { contracts.getObject().active },
            publisher = lazy { publisher.getObject() },
            executor = Executor(executor::execute),
            metrics = lazy { metrics.getIfAvailable { NoAuditMetrics } },
        )

    /** Registers the filter bean once, in its place in the chain; Boot then skips its own registration of it. */
    @Bean
    fun auditRequestEventFilterRegistration(filter: RequestEventFilter): FilterRegistrationBean<RequestEventFilter> =
        FilterRegistrationBean(filter).apply {
            addUrlPatterns("/*")
            setDispatcherTypes(DispatcherType.REQUEST)
            order = FILTER_ORDER
        }

    @Bean
    fun auditHttpSecurityConfigurer(): HttpSecurityConfigurer = AuditHttpSecurityConfigurer()

    companion object {
        // Just before springSecurityFilterChain (-100), after RequestContextFilter (-105).
        const val FILTER_ORDER = -101
        const val EMISSION_EXECUTOR = "auditEmissionExecutor"
    }
}
