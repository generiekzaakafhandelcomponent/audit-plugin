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

import com.ritense.valtimoplugins.audit.activity.Activity
import com.ritense.valtimoplugins.audit.contract.CapturedPrincipal
import com.ritense.valtimoplugins.audit.contract.auditlog.AuditlogContract
import com.ritense.valtimoplugins.audit.request.EndpointLabel
import com.ritense.valtimoplugins.audit.request.Outcome
import com.ritense.valtimoplugins.audit.request.ResolvedRoute
import tools.jackson.databind.node.ObjectNode
import java.time.Instant

/** Renders an activity with the Dutch contract the way its `render` does, without HTTP. */
object ContractRendering {
    class Facts(
        val request: RequestFacts,
        val activity: Activity?,
    )

    fun facts(
        activity: Activity? = null,
        method: String = "GET",
        status: Int = 200,
        principal: CapturedPrincipal =
            CapturedPrincipal("auditor@example.org", setOf("ROLE_USER"), mapOf("preferred_username" to "auditor")),
    ) = Facts(
        RequestFacts(
            requestId = "request-1",
            time = Instant.parse("2026-01-01T00:00:00Z"),
            method = method,
            route = ResolvedRoute("/api/test/{id}", mapOf("id" to "1"), EndpointLabel("Test", "Test")),
            status = status,
            outcome = Outcome.of(status),
            principal = principal,
            clientIp = "127.0.0.1",
            userAgent = null,
            traceId = null,
            errorDetail = null,
        ),
        activity,
    )

    /** Null when the contract sends no event. */
    fun render(
        contract: AuditlogContract,
        facts: Facts,
        partial: Boolean = false,
    ): ObjectNode? {
        val request = facts.request.withOutcome(facts.activity?.outcome)
        if (!contract.shouldEmit(request)) return null
        val event = AuditEventBuilder()
        contract.renderRequest(request, event)
        facts.activity?.let { contract.renderActivity(it, request, event) }
        contract.complete(event, partial)
        return event.build()
    }
}
