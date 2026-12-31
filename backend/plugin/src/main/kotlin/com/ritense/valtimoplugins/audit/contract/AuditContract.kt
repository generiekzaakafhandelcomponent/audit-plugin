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

/**
 * Turns a request into the audit event one customer wants: whether it is sent, which fields, their names,
 * language and shape. One implementation per customer contract, picked with `valtimo.audit.contract`.
 *
 * The contract gets raw data: the request and response with copies of their JSON bodies, the exception
 * and the authentication. It decides everything itself: the fields, the envelope and leaving out personal
 * data. Shared helpers: [RequestFacts.of] for the usual facts, and
 * [com.ritense.valtimoplugins.audit.activity.ValtimoActivities] for what a request did in Valtimo terms.
 *
 * [B] is what [before] reads before the request and hands to [render], e.g. the assignee before a
 * reassignment. A contract without such state is an `AuditContract<Nothing>` and leaves [before] out. To
 * add a few fields to an existing contract with the same [B], delegate to it (`AuditContract<B> by base`)
 * and override [render].
 *
 * [includePatterns] and [excludePatterns] decide which requests reach the contract at all.
 */
interface AuditContract<B : Any> {
    /** The value of `valtimo.audit.contract` that selects this contract. */
    val id: String

    /**
     * The requests this contract sees, in Spring `PathPattern` syntax against the path without context path,
     * optionally with an HTTP method: `POST /api/v1/permissions`. Checked first, before any body is copied.
     */
    val includePatterns: List<String> get() = DEFAULT_INCLUDE_PATTERNS

    /** Requests this contract never sees, even when an include pattern matches. */
    val excludePatterns: List<String> get() = DEFAULT_EXCLUDE_PATTERNS

    /**
     * Called before the request is handled, to read state the request may change, e.g. the assignee before
     * a reassignment. The result goes to [render] as it is and is never sent itself. Runs on the request
     * thread inside the security chain, once the user is authenticated and before authorization, for every
     * selected request: check the path before running a query. Never runs for an anonymous request; [render]
     * then gets null. A thrown exception marks the event partial and [render] gets null.
     */
    fun before(request: AuditRequest): B? = null

    /**
     * Called after the response is sent, on an audit thread: fills [event] and returns its outbox envelope,
     * or null to send no event. [before] is what [AuditContract.before] returned. Use
     * [AuditExchange.attempt] for steps that may fail, so the event is still sent, marked partial.
     */
    fun render(
        exchange: AuditExchange,
        before: B?,
        event: AuditEventBuilder,
    ): AuditEnvelope?

    companion object {
        val DEFAULT_INCLUDE_PATTERNS = listOf("/api/**")
        val DEFAULT_EXCLUDE_PATTERNS =
            listOf(
                "/api/v1/ping",
                "/api/v1/sse/**",
                "POST /api/v1/permissions",
                "/api/operaton-rest/**",
            )
    }
}
