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

import com.ritense.valtimoplugins.audit.activity.ActivityBefore
import com.ritense.valtimoplugins.audit.activity.ValtimoActivities
import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.contract.AuditEventBuilder
import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import com.ritense.valtimoplugins.audit.contract.auditlog.AuditlogContract
import com.ritense.valtimoplugins.audit.service.AuditLookup
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/**
 * What a customer contract looks like: the Dutch contract plus a few fields, built outside the plugin.
 * - `zaak_nummer` on every event about a case, looked up by the contract (stands in for an OpenZaak lookup);
 * - `behandelaar` before and after a case assignment: `voor` read in [before], `na` in [render];
 * - no event for `/excluded` (an exclude pattern) or for application-log searches (decided in [render]).
 *
 * It has before-state of its own next to the base's, so it wraps [Before] around the base's and forwards
 * the patterns itself instead of delegating with `by base`.
 */
class TestCustomerContract(
    private val base: AuditlogContract,
    private val activities: ValtimoActivities,
    private val lookup: AuditLookup,
    private val zaakNummer: TestZaakNummer,
) : AuditContract<TestCustomerContract.Before> {
    override val id = ID
    override val includePatterns = base.includePatterns
    override val excludePatterns = AuditContract.DEFAULT_EXCLUDE_PATTERNS + "${TestApplication.BASE}/excluded"

    class Before(
        val activity: ActivityBefore?,
        /** The assignee before a case assignment; null for another request or an unassigned case. */
        val behandelaarVoor: String?,
    )

    override fun before(request: AuditRequest): Before =
        Before(
            activity = base.before(request),
            behandelaarVoor = assignedCase(request)?.let { lookup.case(it)?.assignee },
        )

    override fun render(
        exchange: AuditExchange,
        before: Before?,
        event: AuditEventBuilder,
    ): AuditEnvelope? {
        if (exchange.request.path == LOGGING) return null
        assignedCase(exchange.request)?.let { documentId ->
            event[BEHANDELAAR] = mapOf("voor" to before?.behandelaarVoor, "na" to lookup.case(documentId)?.assignee)
        }
        // Recognized once, here; the base renders the same activity.
        val activity = exchange.attempt("activity") { activities.recognize(exchange, before?.activity) }
        activity?.case?.let {
            event["zaak_nummer"] =
                exchange.attempt(
                    "zaak-nummer",
                ) { zaakNummer.find(it.documentId) }
        }
        return base.renderRecognized(exchange, activity, event)
    }

    private fun assignedCase(request: AuditRequest) = ASSIGN_PATH.matchEntire(request.path)?.groupValues?.get(1)

    companion object {
        const val ID = "test-customer"
        private const val BEHANDELAAR = "behandelaar"
        private const val LOGGING = "/api/management/v1/logging"
        private val ASSIGN_PATH = Regex("/api/v1/document/([^/]+)/(?:un)?assign")
    }
}

/** Stands in for a lookup in another system, e.g. the OpenZaak zaak id. Counts calls; can be made to fail. */
class TestZaakNummer {
    val calls = AtomicInteger()
    val fail = AtomicBoolean(false)

    fun find(documentId: String): String {
        calls.incrementAndGet()
        check(!fail.get()) { "zaaksysteem down" }
        return "ZAAK-" + documentId.take(8)
    }
}
