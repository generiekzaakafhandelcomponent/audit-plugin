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

package com.ritense.valtimoplugins.audit.plugin

import com.ritense.plugin.events.PluginConfigurationCreatedEvent
import com.ritense.plugin.events.PluginConfigurationDeletedEvent
import com.ritense.plugin.events.PluginConfigurationUpdatedEvent
import com.ritense.plugin.service.PluginService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.event.TransactionalEventListener
import org.springframework.transaction.support.TransactionTemplate
import java.time.Duration
import java.time.Instant
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * The audit plugin configuration, kept in memory for at most 30 seconds so requests don't query it.
 * The TTL lets other replicas follow a change; on this replica a change applies from the next request.
 *
 * Reloads on a request thread, one at a time: while one request reloads, the others go on with the
 * previous value instead of waiting for the database. Only the very first load makes them wait.
 */
@Component
@SkipComponentScan
class AuditConfigurationCache(
    private val pluginService: PluginService,
    transactionManager: PlatformTransactionManager,
) {
    private val transaction = TransactionTemplate(transactionManager).apply { isReadOnly = true }

    @Volatile
    private var active: Boolean = false

    @Volatile
    private var loadedAt: Instant = Instant.MIN

    @Volatile
    private var loaded = false

    private val reloading = ReentrantLock()

    /** True when the plugin is configured and active. */
    fun isActive(): Boolean {
        if (isStale()) {
            if (loaded) {
                if (reloading.tryLock()) {
                    try {
                        if (isStale()) reload()
                    } finally {
                        reloading.unlock()
                    }
                }
            } else {
                reloading.withLock { if (isStale()) reload() }
            }
        }
        return active
    }

    private fun isStale() = loadedAt.plus(TTL).isBefore(Instant.now())

    @TransactionalEventListener(
        classes = [
            PluginConfigurationCreatedEvent::class,
            PluginConfigurationUpdatedEvent::class,
            PluginConfigurationDeletedEvent::class,
        ],
        fallbackExecution = true,
    )
    fun clear() {
        loadedAt = Instant.MIN
    }

    private fun reload() {
        try {
            active =
                transaction.execute {
                    pluginService
                        .findPluginConfigurations(AuditPlugin::class.java)
                        .firstOrNull()
                        ?.let { (pluginService.createInstance(it) as AuditPlugin).active }
                } ?: false
        } catch (e: Exception) {
            logger.warn(e) { "Failed to load the audit plugin configuration; keeping the previous one" }
        }
        loaded = true
        loadedAt = Instant.now()
    }

    companion object {
        private val TTL = Duration.ofSeconds(30)
        private val logger = KotlinLogging.logger {}
    }
}
