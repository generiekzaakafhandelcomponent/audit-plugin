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

package com.ritense.valtimoplugins.audit.contract

import com.ritense.valtimoplugins.audit.request.ResolvedRoute
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.security.core.Authentication
import java.time.Instant

/**
 * The handled request as a contract sees it: raw data only, copied when the response was complete. Holds
 * no servlet objects and no beans: [AuditContract.render] runs after the response is sent, on an audit
 * thread. [RequestFacts.of] derives the usual facts from it.
 */
class AuditExchange(
    val request: AuditRequest,
    val response: AuditResponse,
    /** The exception the request ended with, when it was not turned into an error response. */
    val failure: Throwable?,
    /** The exception an error response was made from, e.g. by an exception handler or an access denial. */
    val handledException: Throwable?,
    /** As the security chain left it; null for a request that never got one. */
    val authentication: Authentication?,
    /** Who made the request, with all token claims; null for an anonymous request. */
    val principal: CapturedPrincipal?,
    /** The logging MDC of the request thread, e.g. the trace id when tracing is on. */
    val mdc: Map<String, String>,
    /** The MVC route the request was (or would be) dispatched to, with all its path variables. */
    val route: ResolvedRoute,
    /** The id of this request's audit event. */
    val requestId: String,
    /** When the request arrived. */
    val start: Instant,
    /** Steps that failed before the request. */
    beforeFailures: List<String> = emptyList(),
) {
    private val failedSteps = beforeFailures.toMutableList()

    /** The steps that failed, before the request and while rendering; counted in the metrics afterwards. */
    val failures: List<String> get() = failedSteps.toList()

    /** True once a step failed: the event is then incomplete. */
    val partial: Boolean get() = failedSteps.isNotEmpty()

    /** Marks the event partial; [step] names what failed, in metrics and logs. */
    fun failed(step: String) {
        failedSteps += step
    }

    /** Runs [block]; on an exception logs it, marks the event partial and returns null. */
    fun <T> attempt(
        step: String,
        block: () -> T,
    ): T? =
        try {
            block()
        } catch (e: Exception) {
            logger.warn { "Audit step $step failed: ${e.javaClass.simpleName}" }
            logger.debug(e) { "Audit step $step failed" }
            failed(step)
            null
        }

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}
