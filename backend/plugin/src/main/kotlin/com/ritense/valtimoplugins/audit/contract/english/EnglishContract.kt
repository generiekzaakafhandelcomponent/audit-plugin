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

package com.ritense.valtimoplugins.audit.contract.english

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimoplugins.audit.activity.Activity
import com.ritense.valtimoplugins.audit.activity.ActivityBefore
import com.ritense.valtimoplugins.audit.activity.ApplicationLogSearched
import com.ritense.valtimoplugins.audit.activity.AssigneeChange
import com.ritense.valtimoplugins.audit.activity.CaseAssignmentChanged
import com.ritense.valtimoplugins.audit.activity.CaseListViewed
import com.ritense.valtimoplugins.audit.activity.CaseOpened
import com.ritense.valtimoplugins.audit.activity.Change
import com.ritense.valtimoplugins.audit.activity.DocumentOpened
import com.ritense.valtimoplugins.audit.activity.FormSubmitted
import com.ritense.valtimoplugins.audit.activity.InspectionDocumentChanged
import com.ritense.valtimoplugins.audit.activity.InspectionLogsSearched
import com.ritense.valtimoplugins.audit.activity.InspectionOpened
import com.ritense.valtimoplugins.audit.activity.InspectionPart
import com.ritense.valtimoplugins.audit.activity.InspectionPartViewed
import com.ritense.valtimoplugins.audit.activity.InspectionTab
import com.ritense.valtimoplugins.audit.activity.InspectionTabOpened
import com.ritense.valtimoplugins.audit.activity.InspectionVariableChanged
import com.ritense.valtimoplugins.audit.activity.LogFilter
import com.ritense.valtimoplugins.audit.activity.NoteAdded
import com.ritense.valtimoplugins.audit.activity.SearchResults
import com.ritense.valtimoplugins.audit.activity.TabOpened
import com.ritense.valtimoplugins.audit.activity.TaskAssignmentChanged
import com.ritense.valtimoplugins.audit.activity.TaskCompleted
import com.ritense.valtimoplugins.audit.activity.TaskInfo
import com.ritense.valtimoplugins.audit.activity.TaskListViewed
import com.ritense.valtimoplugins.audit.activity.TaskOpened
import com.ritense.valtimoplugins.audit.activity.ValtimoActivities
import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.contract.AuditEventBuilder
import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import com.ritense.valtimoplugins.audit.contract.RequestFacts
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.request.Outcome
import org.springframework.stereotype.Component

/**
 * A generic English contract (`generic-en`). Unlike `auditlog-nl` it also sends client errors (400,
 * 404, 409, ...) with their HTTP status, and keeps the route on every event.
 */
@Component
@SkipComponentScan
open class EnglishContract(
    private val activities: ValtimoActivities,
) : AuditContract<ActivityBefore> {
    override val id = ID

    override fun before(request: AuditRequest): ActivityBefore? = activities.before(request)

    override fun render(
        exchange: AuditExchange,
        before: ActivityBefore?,
        event: AuditEventBuilder,
    ): AuditEnvelope? {
        // No event for an anonymous request: there is nobody to attribute it to. Checked before any lookup.
        if (exchange.principal == null) return null
        val activity = exchange.attempt("activity") { activities.recognize(exchange, before) }
        return renderRecognized(exchange, activity, event)
    }

    /**
     * [render] for an [activity] already recognized: for a contract that delegates to this one and needs the
     * activity itself, so it is recognized once.
     */
    fun renderRecognized(
        exchange: AuditExchange,
        activity: Activity?,
        event: AuditEventBuilder,
    ): AuditEnvelope? {
        val facts = RequestFacts.of(exchange) ?: return null
        val request = facts.withOutcome(activity?.outcome)
        renderRequest(request, event)
        activity?.let { exchange.attempt("render:${it::class.simpleName}") { renderActivity(it, request, event) } }
        complete(event, exchange.partial)
        return AuditEnvelope(request.principal.name, request.principal.roles)
    }

    /** The fields every event has. */
    fun renderRequest(
        request: RequestFacts,
        event: AuditEventBuilder,
    ) {
        event["time"] = request.time.toString()
        event["source"] = SOURCE
        event["action"] = if (request.isRead) "api.read" else "api.write"
        event["result"] =
            when (request.outcome) {
                Outcome.SUCCESS -> "success"
                Outcome.DENIED -> "denied"
                Outcome.ERROR -> "error"
                Outcome.CLIENT_ERROR -> "client_error"
            }
        event["status"] = request.status
        when (request.outcome) {
            Outcome.DENIED, Outcome.CLIENT_ERROR -> event["reason"] = request.statusName
            Outcome.ERROR -> event["error"] = request.errorDetail
            Outcome.SUCCESS -> Unit
        }
        event["route"] = "${request.method} ${request.route.route}"
        event["path_variables"] = request.route.pathVariables.takeIf { it.isNotEmpty() }
        event["label"] = request.route.label?.en
        event["client"] =
            linkedMapOf("ip" to request.clientIp, "user_agent" to request.userAgent).filterValues { it != null }
        event["trace_id"] = request.traceId
    }

    /** The fields of what the request did. */
    fun renderActivity(
        activity: Activity,
        request: RequestFacts,
        event: AuditEventBuilder,
    ) {
        val principal = request.principal
        event["action"] = action(activity)
        event.case(activity.case)
        when (activity) {
            is CaseListViewed -> {
                event["case_definition"] = activity.caseDefinition
                event["case_definition_group"] = activity.caseDefinitionGroup
                event["page"] = activity.page + 1
                event["filter"] = activity.filter
                activity.results?.let { event.results(it) }
            }
            is TaskListViewed -> {
                event["case_definition"] = activity.caseDefinition
                event["page"] = activity.page + 1
                event["filter"] = activity.filter
                activity.results?.let { event.results(it) }
            }
            is CaseOpened -> event["assigned_to"] = otherAssignee(activity.case?.assignee, principal.username)
            is TabOpened -> {
                event["tab"] = activity.tab.key
                event["tab_label"] = activity.tab.label
                event["assigned_to"] = otherAssignee(activity.case?.assignee, principal.username)
            }
            is DocumentOpened -> {
                event["document_id"] = activity.documentId
                event["file_name"] = activity.fileName
            }
            is NoteAdded -> Unit
            is TaskOpened ->
                activity.task?.let {
                    event.task(it)
                    event["assigned_to"] = otherAssignee(it.ref.assignee, principal.username)
                }
            is TaskCompleted -> {
                activity.task?.let { event.task(it) }
                event["choices"] = activity.choices
            }
            is FormSubmitted -> event["form"] = activity.form
            is CaseAssignmentChanged -> {
                activity.batchDocumentIds?.let {
                    event["documents"] = it
                    event["count"] = it.size
                }
                activity.assignee?.let { event["assignment"] = assignment(it) }
                activity.team?.let { event["team"] = mapOf("to" to it.new) }
            }
            is TaskAssignmentChanged -> {
                activity.batchTaskIds?.let {
                    event["tasks"] = it
                    event["count"] = it.size
                }
                activity.task?.let { event.task(it) }
                activity.assignee?.let { event["assignment"] = assignment(it) }
                activity.team?.let { event["team"] = mapOf("to" to it.new) }
            }
            is InspectionOpened -> {
                event["inspection_tab"] = tab(activity.tab)
                event["assigned_to"] = otherAssignee(activity.case?.assignee, principal.username)
            }
            is InspectionTabOpened -> event["inspection_tab"] = tab(activity.tab)
            is InspectionPartViewed -> {
                event["inspection_tab"] = tab(activity.tab)
                event["part"] = part(activity.part)
            }
            is InspectionLogsSearched -> {
                event["inspection_tab"] = tab(InspectionTab.LOGS)
                event["page"] = activity.page + 1
                event["log_filter"] = activity.filter?.let(::logFilter)
                event["total_results"] = activity.total
            }
            is InspectionDocumentChanged -> {
                event["part"] = part(activity.part)
                event["version"] = activity.version?.let { mapOf("from" to it.from, "to" to it.to) }
                event["changed_paths"] = activity.changedPaths
            }
            is InspectionVariableChanged -> {
                event["inspection_tab"] = tab(InspectionTab.PROCESSES)
                event["part"] = part(activity.processInstance)
                event["variable"] = activity.variable
            }
            is ApplicationLogSearched -> {
                event["page"] = activity.page + 1
                event["log_filter"] = activity.filter?.let(::logFilter)
                event["total_results"] = activity.total
            }
        }
    }

    fun complete(
        event: AuditEventBuilder,
        partial: Boolean,
    ) {
        if (partial) event["enrichment"] = "partial"
    }

    private fun action(activity: Activity): String =
        when (activity) {
            is CaseListViewed -> "case_list.viewed"
            is TaskListViewed -> "task_list.viewed"
            is CaseOpened -> "case.opened"
            is TabOpened -> "tab.opened"
            is DocumentOpened -> "document.opened"
            is NoteAdded -> "note.added"
            is TaskOpened -> "task.opened"
            is TaskCompleted -> "task.completed"
            is FormSubmitted -> "form.submitted"
            is CaseAssignmentChanged -> "case.assignment.changed"
            is TaskAssignmentChanged -> "task.assignment.changed"
            is InspectionOpened -> "inspection.opened"
            is InspectionTabOpened -> "inspection.tab.opened"
            is InspectionPartViewed -> "inspection.part.viewed"
            is InspectionLogsSearched -> "inspection.logs.searched"
            is InspectionDocumentChanged -> "inspection.document.changed"
            is InspectionVariableChanged ->
                when (activity.change) {
                    Change.ADDED -> "inspection.variable.added"
                    Change.CHANGED -> "inspection.variable.changed"
                    Change.REMOVED -> "inspection.variable.removed"
                }
            is ApplicationLogSearched -> "application_log.searched"
        }

    private fun AuditEventBuilder.case(case: CaseRef?) {
        case ?: return
        this["object"] =
            linkedMapOf("type" to "case", "id" to case.documentId, "case_definition" to case.caseDefinitionKey)
                .filterValues { it != null }
    }

    private fun AuditEventBuilder.task(task: TaskInfo) {
        this["task"] = task.name
        this["form"] = task.form
    }

    private fun AuditEventBuilder.results(results: SearchResults) {
        this["total_results"] = results.total
        this["shown_documents"] = results.documentIds
    }

    /** The assignee when it is someone other than the actor; null when unassigned or unknown. */
    private fun otherAssignee(
        assignee: String?,
        actor: String?,
    ): String? {
        if (assignee.isNullOrEmpty() || actor == null) return null
        return assignee.takeUnless { it.equals(actor, ignoreCase = true) }
    }

    private fun assignment(change: AssigneeChange): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        if (change.previousKnown) map["from"] = change.previous
        map["to"] = change.new
        return map
    }

    private fun tab(tab: InspectionTab) = tab.name.lowercase()

    private fun part(part: InspectionPart): Map<String, Any?> =
        when (part) {
            is InspectionPart.BuildingBlock ->
                mapOf(
                    "type" to "building_block",
                    "id" to part.documentId,
                    "name" to part.key,
                )
            is InspectionPart.Document -> mapOf("type" to "document", "id" to part.documentId)
            is InspectionPart.ProcessInstance ->
                mapOf(
                    "type" to "process_instance",
                    "id" to part.id,
                    "name" to part.definitionKey,
                )
            is InspectionPart.ZgwSection -> mapOf("type" to "zgw_section", "name" to part.name)
        }.filterValues { it != null }

    private fun logFilter(filter: LogFilter): Map<String, Any?> =
        linkedMapOf(
            "level" to filter.level,
            "after" to filter.after,
            "before" to filter.before,
            "message_searched" to filter.messageSearched,
            "property_keys" to filter.propertyKeys,
        ).filterValues { it != null }

    companion object {
        const val ID = "generic-en"
        const val SOURCE = "valtimo"
    }
}
