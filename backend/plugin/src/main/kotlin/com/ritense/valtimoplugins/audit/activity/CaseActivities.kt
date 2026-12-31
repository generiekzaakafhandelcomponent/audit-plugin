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

package com.ritense.valtimoplugins.audit.activity

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.service.AuditLookup
import org.springframework.http.ContentDisposition
import org.springframework.http.HttpHeaders
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/** Case lists, the case page and its tabs, documents, notes and case assignment. */
@Component
@SkipComponentScan
class CaseActivities(
    private val lookup: AuditLookup,
    private val userNames: UserNames,
    private val objectMapper: ObjectMapper,
) {
    /**
     * A case list opened, paged, filtered or searched. Filter values are kept only for enumerated fields
     * (dropdowns, booleans, assignee filter, statuses, tags); others are masked.
     */
    fun list(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): CaseListViewed {
        val caseDefinition = variables["caseDefinitionName"]
        return CaseListViewed(
            caseDefinition = caseDefinition,
            caseDefinitionGroup = variables["groupKey"],
            page = exchange.request.page(),
            filter =
                exchange.request.json(objectMapper)?.let { body ->
                    filter(body, caseDefinition?.let { lookup.enumeratedSearchFields(it) }.orEmpty())
                },
            results = exchange.successResponse(objectMapper)?.searchResults(),
        )
    }

    /** The case detail page: only it lists the tabs of a document. Opening the first tab is its own [TabOpened]. */
    fun opened(variables: Map<String, String>) = CaseOpened(lookup.caseOrStub(variables.variable("documentId")))

    /**
     * The request that loads a tab's content. Standard tabs are recognised by the endpoint they call; a
     * formio tab by its form; custom tabs make no request.
     */
    fun tabOpened(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): TabOpened? {
        val documentId = variables["documentId"] ?: exchange.request.query("documentId") ?: return null
        val tabKey = variables["tabKey"]
        val formKey = variables["formKey"]
        val case = lookup.case(documentId)
        val tab =
            when {
                tabKey != null -> case?.let { lookup.tabInfo(it, tabKey) } ?: TabInfo(tabKey, null)
                formKey != null -> formTab(case, formKey) ?: return null
                else -> standardTab(case, standardContentKey(exchange.route.route, exchange.request.path))
            }
        return TabOpened(case ?: lookup.caseOrStub(documentId), tab)
    }

    /**
     * Preview or download of a Documenten API document, with the document id and the file name Valtimo
     * sends along. The title itself is only in the Documenten API and is not fetched.
     */
    fun documentOpened(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ) = DocumentOpened(
        case = variables["caseDocumentId"]?.let { lookup.caseOrStub(it) },
        documentId = variables["documentId"],
        fileName = exchange.response.header(HttpHeaders.CONTENT_DISPOSITION)?.let(::fileName),
    )

    /** A note added to a case: the text is never included. */
    fun noteAdded(variables: Map<String, String>) = NoteAdded(lookup.caseOrStub(variables.variable("documentId")))

    /** The case before an assignment: its current assignee. */
    fun assignmentBefore(variables: Map<String, String>): CaseRef? = variables["documentId"]?.let { lookup.case(it) }

    /** Claim, assign to someone else, or unassign a case; also the batch assign. */
    fun assignment(
        exchange: AuditExchange,
        variables: Map<String, String>,
        before: CaseRef?,
    ): CaseAssignmentChanged {
        val documentId = variables["documentId"]
        val unassign = exchange.request.path.endsWith("/unassign")
        val body = if (unassign) null else exchange.request.json(objectMapper)
        val batch =
            if (documentId == null) {
                body
                    ?.get("documentIds")
                    ?.values()
                    ?.map { it.asString() }
                    .orEmpty()
            } else {
                null
            }
        val assigneeId = if (unassign) "" else body.assignValue("assigneeId")
        val team = if (unassign) "" else body.assignValue("assignedTeamKey")
        return CaseAssignmentChanged(
            case = documentId?.let { before ?: lookup.caseOrStub(it) },
            batchDocumentIds = batch,
            assignee = assigneeId?.let { assigneeChange(before?.assignee, before != null, userNames.usernameOrId(it)) },
            team = team?.let { TeamChange(it.ifEmpty { null }) },
        )
    }

    // Same endpoint serves the summary and formio widgets: only a configured formio tab is a tab.
    private fun formTab(
        case: CaseRef?,
        formKey: String,
    ): TabInfo? {
        case ?: return null
        lookup.tabByContent(case, "FORMIO", formKey)?.let { return TabInfo(it.key, it.name) }
        if (formKey == "${case.caseDefinitionKey}.summary") return standardTab(case, "summary")
        return null
    }

    private fun standardTab(
        case: CaseRef?,
        contentKey: String,
    ): TabInfo {
        val tab = case?.let { lookup.tabByContent(it, "STANDARD", contentKey) }
        return TabInfo(tab?.key ?: contentKey, tab?.name)
    }

    private fun standardContentKey(
        route: String,
        path: String,
    ): String =
        when {
            path.endsWith("/audit") -> "audit"
            path.endsWith("/files") -> "documents"
            path.endsWith("/note") -> "notes"
            path.endsWith("/timers") -> "progress"
            else -> route
        }

    private fun AuditLookup.tabInfo(
        case: CaseRef,
        tabKey: String,
    ): TabInfo? = tab(case, tabKey)?.let { TabInfo(it.key, it.name) }

    /** The file name Valtimo sends with the download (`bestandsnaam` in the Documenten API). */
    private fun fileName(header: String): String? =
        runCatching { ContentDisposition.parse(header).filename }.getOrNull()?.takeIf { it.isNotBlank() }

    companion object {
        fun filter(
            body: JsonNode,
            enumeratedKeys: Set<String>,
        ): Map<String, Any?> {
            val filter = linkedMapOf<String, Any?>()
            body.text("assigneeFilter")?.let { filter["assigneeFilter"] = it }
            body.text("searchOperator")?.let { filter["searchOperator"] = it }
            listOf("statusFilter", "caseTagsFilter").forEach { key ->
                body.get(key)?.takeIf { it.isArray && !it.isEmpty }?.let { values ->
                    filter[key] = values.values().map { if (it.isNull) null else it.asString() }
                }
            }
            body.text("globalSearchFilter")?.takeIf { it.isNotBlank() }?.let { filter["globalSearchFilter"] = MASKED }
            body.get("otherFilters")?.values()?.forEach { other ->
                val key = other.text("key") ?: return@forEach
                filter[key] =
                    if (key in enumeratedKeys && other.get("values")?.isArray == true) {
                        other.get("values").values().map { it.asString() }
                    } else {
                        MASKED
                    }
            }
            return filter
        }
    }
}
