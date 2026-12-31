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

package com.ritense.valtimoplugins.audit.contract.auditlog

import com.ritense.valtimoplugins.audit.activity.AssigneeChange
import com.ritense.valtimoplugins.audit.contract.CapturedPrincipal

/** `toewijzing`: `van` only when the state before the request was read; `null` meaning unassigned. */
internal fun toewijzing(change: AssigneeChange): Map<String, Any?> {
    val toewijzing = linkedMapOf<String, Any?>()
    if (change.previousKnown) toewijzing["van"] = change.previous
    toewijzing["naar"] = change.new
    return toewijzing
}

/**
 * `toegewezen_aan`: the username of the assignee, only when the case or task is assigned to someone other
 * than the actor. Null when unassigned, assigned to the actor, or when the actor's username is unknown.
 */
internal fun toegewezenAan(
    assignee: String?,
    principal: CapturedPrincipal,
): String? {
    if (assignee.isNullOrEmpty()) return null
    val username = principal.username ?: return null
    return assignee.takeUnless { it.equals(username, ignoreCase = true) }
}
