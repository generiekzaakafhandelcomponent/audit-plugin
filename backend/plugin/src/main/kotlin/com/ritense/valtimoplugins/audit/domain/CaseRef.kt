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

package com.ritense.valtimoplugins.audit.domain

data class CaseRef(
    /** The case document id: for a building-block document, the id of its case. */
    val documentId: String,
    val caseDefinitionKey: String?,
    val caseDefinitionVersionTag: String?,
    /** Keycloak username of the assignee. */
    val assignee: String?,
    val version: Long?,
    /** Set when the looked-up document was a building-block document. */
    val buildingBlockDocumentId: String? = null,
    /** Building-block definition key, set together with [buildingBlockDocumentId]. */
    val buildingBlockKey: String? = null,
    /** False for a stub: the id is a UUID but no such document was found, so only [documentId] is set. */
    val known: Boolean = true,
) {
    companion object {
        fun stub(documentId: String) = CaseRef(documentId, null, null, null, null, known = false)
    }
}
