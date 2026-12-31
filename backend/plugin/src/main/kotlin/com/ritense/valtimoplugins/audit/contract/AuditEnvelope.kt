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

/** The outbox envelope of an event, returned by [AuditContract.render]. */
data class AuditEnvelope(
    val userId: String,
    val roles: Set<String>,
    /** CloudEvent type. */
    val type: String = TYPE,
    val resultType: String = RESULT_TYPE,
) {
    companion object {
        const val TYPE = "com.ritense.valtimo.request.processed"
        const val RESULT_TYPE = "com.ritense.valtimoplugins.audit.AuditRequestEvent"
    }
}
