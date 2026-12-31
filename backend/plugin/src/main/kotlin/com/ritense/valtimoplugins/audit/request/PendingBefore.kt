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

import io.github.oshai.kotlinlogging.KotlinLogging

/**
 * The before-state of one request, read by [BeforeStateFilter] inside the security chain once the user is
 * authenticated, never for an anonymous request. Created by [RequestEventFilter] and kept as a request
 * attribute until then. Read at most once, on the request thread.
 */
class PendingBefore(
    private val reader: () -> Any?,
) {
    /** True once [read] ran, whether it succeeded or not. */
    var read = false
        private set

    /** True when [read] threw: the event is then partial. */
    var failed = false
        private set

    /** What the contract's `before` returned; null before [read], or when it failed. */
    var value: Any? = null
        private set

    fun read() {
        if (read) return
        read = true
        try {
            value = reader()
        } catch (e: Throwable) {
            if (isFatal(e)) throw e
            failed = true
            logger.warn { "Audit contract failed before the request: ${e.javaClass.simpleName}" }
            logger.debug(e) { "Audit contract failed before the request" }
        }
    }

    companion object {
        val ATTRIBUTE: String = PendingBefore::class.java.name
        private val logger = KotlinLogging.logger {}
    }
}
