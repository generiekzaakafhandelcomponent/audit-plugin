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

package com.ritense.valtimoplugins.audit.request

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.context.SmartLifecycle
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * Renders and sends audit events after the response, so neither a slow contract (e.g. a remote lookup)
 * nor the outbox write delays the request.
 *
 * Bounded: with the queue full, the request thread renders the event itself. Under overload requests slow
 * down rather than events being dropped. On shutdown it stops after the web server, so no request adds
 * work, and sends what is queued, for at most [shutdownTimeout]. Events still queued when the JVM dies are
 * lost: they were never written to the outbox.
 *
 * Deliberately not a [java.util.concurrent.Executor]: Spring Boot skips its `applicationTaskExecutor` when the
 * context already has an Executor bean.
 */
@Component
@SkipComponentScan
open class AuditEmissionExecutor(
    threads: Int = DEFAULT_THREADS,
    queueCapacity: Int = DEFAULT_QUEUE_CAPACITY,
    private val shutdownTimeout: Duration = DEFAULT_SHUTDOWN_TIMEOUT,
) : SmartLifecycle {
    private val threadCount = AtomicInteger()
    private val pool =
        ThreadPoolExecutor(
            threads,
            threads,
            0,
            TimeUnit.MILLISECONDS,
            LinkedBlockingQueue(queueCapacity),
            { runnable ->
                Thread(runnable, "audit-emission-${threadCount.incrementAndGet()}").apply { isDaemon = true }
            },
            ThreadPoolExecutor.CallerRunsPolicy(),
        )

    @Volatile
    private var running = false

    /** Events waiting to be rendered. */
    val queued: Int get() = pool.queue.size

    open fun execute(command: Runnable) {
        // After shutdown CallerRunsPolicy would silently drop the event: run it here instead.
        if (pool.isShutdown) command.run() else pool.execute(command)
    }

    override fun start() {
        running = true
    }

    override fun stop() {
        running = false
        pool.shutdown()
        if (!pool.awaitTermination(shutdownTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
            val dropped = pool.shutdownNow().size
            logger.warn { "Audit emission did not finish within $shutdownTimeout: $dropped audit events not sent" }
        }
    }

    override fun isRunning() = running

    // Stops after the web server (DEFAULT_PHASE - 2048): later phases stop first.
    override fun getPhase() = SmartLifecycle.DEFAULT_PHASE - 4096

    companion object {
        const val DEFAULT_THREADS = 2
        const val DEFAULT_QUEUE_CAPACITY = 1_000
        val DEFAULT_SHUTDOWN_TIMEOUT: Duration = Duration.ofSeconds(30)
        private val logger = KotlinLogging.logger {}
    }
}
