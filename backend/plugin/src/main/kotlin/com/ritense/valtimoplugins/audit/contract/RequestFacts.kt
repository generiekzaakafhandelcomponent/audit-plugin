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

import com.ritense.valtimoplugins.audit.request.Outcome
import com.ritense.valtimoplugins.audit.request.ResolvedRoute
import org.springframework.http.HttpStatus
import java.time.Instant

/**
 * The facts most contracts want, derived from the raw [AuditExchange] by [of]. A shared helper: a contract
 * that wants other choices (another trace source, other path variables) reads the exchange itself.
 */
data class RequestFacts(
    val requestId: String,
    val time: Instant,
    val method: String,
    /** The route with only the path variables in [PATH_VARIABLE_ALLOWLIST]. */
    val route: ResolvedRoute,
    val status: Int,
    /** From the status; a contract may replace it, see [withOutcome]. */
    val outcome: Outcome,
    val principal: CapturedPrincipal,
    val clientIp: String?,
    /** At most 512 characters. */
    val userAgent: String?,
    val traceId: String?,
    /** For an error: the first line of the exception message, else the exception class, else the status name. */
    val errorDetail: String?,
) {
    val isRead: Boolean get() = method in READ_METHODS

    /** E.g. `FORBIDDEN`, or the number for an unknown status. */
    val statusName: String get() = HttpStatus.resolve(status)?.name ?: status.toString()

    /** These facts with [outcome] instead, e.g. a 404 that means "no draft yet"; unchanged when null. */
    fun withOutcome(outcome: Outcome?): RequestFacts = if (outcome == null) this else copy(outcome = outcome)

    companion object {
        val READ_METHODS = setOf("GET", "HEAD")
        const val TRACEPARENT_HEADER = "traceparent"
        private const val MDC_TRACE_ID = "traceId"
        private const val NO_TRACE = "00000000000000000000000000000000"
        private const val USER_AGENT_HEADER = "User-Agent"
        private const val USER_AGENT_MAX_LENGTH = 512
        private const val DETAIL_MAX_LENGTH = 512
        private val TRACE_ID = Regex("^[0-9a-f]{32}$")
        private val TRACEPARENT = Regex("^[0-9a-f]{2}-([0-9a-f]{32})-[0-9a-f]{16}-[0-9a-f]{2}$")

        /** Path variable names whose values may be sent; all others are left out. */
        val PATH_VARIABLE_ALLOWLIST =
            setOf(
                "id",
                "documentId",
                "caseId",
                "caseDocumentId",
                "taskId",
                "processInstanceId",
                "processDefinitionId",
                "processDefinitionKey",
                "caseDefinitionKey",
                "caseDefinitionName",
                "caseDefinitionVersionTag",
                "documentDefinitionName",
                "tabKey",
                "processLinkId",
                "formFlowId",
                "formDefinitionId",
                "noteId",
                "resourceId",
                "pluginConfigurationId",
                "buildingBlockInstanceId",
            )

        /** The facts of [exchange]; null for an anonymous request. */
        fun of(exchange: AuditExchange): RequestFacts? {
            val principal = exchange.principal ?: return null
            val request = exchange.request
            val status = exchange.status
            val outcome = Outcome.of(status)
            val pathVariables = exchange.route.pathVariables.filterKeys { it in PATH_VARIABLE_ALLOWLIST }
            val failure = exchange.failure ?: exchange.handledException
            return RequestFacts(
                requestId = exchange.requestId,
                time = exchange.start,
                method = request.method,
                route = exchange.route.copy(pathVariables = pathVariables),
                status = status,
                outcome = outcome,
                principal = principal,
                clientIp = request.remoteAddr,
                userAgent = request.header(USER_AGENT_HEADER)?.take(USER_AGENT_MAX_LENGTH),
                traceId = traceId(exchange),
                errorDetail = if (outcome == Outcome.ERROR) detail(failure, status) else null,
            )
        }

        /** The server-side trace (also in the log lines) when tracing is on, else the caller's `traceparent`. */
        private fun traceId(exchange: AuditExchange): String? =
            exchange.mdc[MDC_TRACE_ID]?.takeIf { TRACE_ID.matches(it) && it != NO_TRACE }
                ?: exchange.request
                    .header(TRACEPARENT_HEADER)
                    ?.let { TRACEPARENT.matchEntire(it)?.groupValues?.get(1) }

        /** First line of the exception message, else the exception class, else the HTTP status. */
        private fun detail(
            exception: Throwable?,
            status: Int,
        ): String =
            exception
                ?.message
                ?.lineSequence()
                ?.firstOrNull()
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.take(DETAIL_MAX_LENGTH)
                ?: exception?.javaClass?.simpleName
                ?: HttpStatus.resolve(status)?.name
                ?: status.toString()
    }
}
