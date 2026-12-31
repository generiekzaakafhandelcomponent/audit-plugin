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

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimoplugins.audit.activity.Activity
import com.ritense.valtimoplugins.audit.activity.ActivityBefore
import com.ritense.valtimoplugins.audit.activity.ApplicationLogSearched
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
import com.ritense.valtimoplugins.audit.activity.TeamChange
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
 * The Dutch Auditlog-event contract (`auditlog-nl`), the default. A client error other than 401/403
 * (e.g. 400, 404, 409) sends no event: nothing was shown or changed and it is no denial.
 *
 * See `ValtimoActivities` for which request becomes which action.
 */
@Component
@SkipComponentScan
open class AuditlogContract(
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
        if (!shouldEmit(request)) return null
        renderRequest(request, event)
        activity?.let { exchange.attempt("render:${it::class.simpleName}") { renderActivity(it, request, event) } }
        complete(event, exchange.partial)
        return AuditEnvelope(request.principal.name, request.principal.roles)
    }

    fun shouldEmit(request: RequestFacts) = request.outcome != Outcome.CLIENT_ERROR

    /** The fields every event has. */
    fun renderRequest(
        request: RequestFacts,
        event: AuditEventBuilder,
    ) {
        event[Field.TIME] = request.time.toString()
        event[Field.SOURCE] = SOURCE
        event[Field.ACTION] = if (request.isRead) ACTION_READ else ACTION_WRITE
        event[Field.RESULT] = result(request.outcome)
        when (request.outcome) {
            Outcome.DENIED -> event[Field.REASON] = request.statusName
            Outcome.ERROR -> event[Field.DETAIL] = request.errorDetail
            Outcome.SUCCESS, Outcome.CLIENT_ERROR -> Unit
        }
        event[Field.ROUTE] = "${request.method} ${request.route.route}"
        event[Field.PATH_VARIABLES] = request.route.pathVariables.takeIf { it.isNotEmpty() }
        event[Field.LABEL] = request.route.label?.let { mapOf("en" to it.en, "nl" to it.nl) }
        event[Field.CLIENT] =
            linkedMapOf("ip" to request.clientIp, "user_agent" to request.userAgent).filterValues { it != null }
        event[Field.TRACE_ID] = request.traceId
    }

    /** The fields of what the request did. */
    fun renderActivity(
        activity: Activity,
        request: RequestFacts,
        event: AuditEventBuilder,
    ) {
        val principal = request.principal
        when (activity) {
            is CaseListViewed -> {
                event[Field.ACTION] = "zaaklijst.bekeken"
                activity.caseDefinition?.let { event[Field.CASE_DEFINITION] = it }
                activity.caseDefinitionGroup?.let { event[Field.CASE_DEFINITION_GROUP] = it }
                event[Field.PAGINA] = activity.page + 1
                activity.filter?.let { event[Field.FILTER] = it }
                activity.results?.let { event.results(it) }
            }
            is TaskListViewed -> {
                event[Field.ACTION] = "taaklijst.bekeken"
                event[Field.PAGINA] = activity.page + 1
                activity.caseDefinition?.let { event[Field.CASE_DEFINITION] = it }
                event[Field.FILTER] = activity.filter
                activity.results?.let { event.results(it) }
            }
            is CaseOpened -> {
                event[Field.ACTION] = "dossier.geopend"
                event.zaak(activity.case)
                event[Field.TOEGEWEZEN_AAN] = activity.case?.let { toegewezenAan(it.assignee, principal) }
            }
            is TabOpened -> {
                event[Field.ACTION] = "tab.geopend"
                event.zaak(activity.case)
                event[Field.TAB] = activity.tab.key
                event[Field.TAB_LABEL] = activity.tab.label
                event[Field.TOEGEWEZEN_AAN] = activity.case?.let { toegewezenAan(it.assignee, principal) }
            }
            is DocumentOpened -> {
                event[Field.ACTION] = "document.geopend"
                event.zaak(activity.case)
                event[Field.TAB] = "documents"
                event[Field.DOCUMENT_ID] = activity.documentId
                event[Field.DOCUMENT_BESTANDSNAAM] = activity.fileName
            }
            is NoteAdded -> {
                event[Field.ACTION] = "notitie.toegevoegd"
                event.zaak(activity.case)
                event[Field.TAB] = "notes"
            }
            is TaskOpened -> {
                event[Field.ACTION] = "taak.geopend"
                val task = activity.task ?: return
                event.zaak(activity.case)
                event.task(task)
                event[Field.TOEGEWEZEN_AAN] = toegewezenAan(task.ref.assignee, principal)
            }
            is TaskCompleted -> {
                event[Field.ACTION] = "taak.afgerond"
                event.zaak(activity.case)
                activity.task?.let { event.task(it) }
                activity.choices?.let { choices ->
                    event[Field.UITKOMST] =
                        choices.mapValues { (_, value) -> if (value is Boolean) yesNo(value) else value }
                }
            }
            is FormSubmitted -> {
                event[Field.ACTION] = "formulier.ingediend"
                event.zaak(activity.case)
                activity.form?.let { event[Field.FORMULIER] = it }
            }
            is CaseAssignmentChanged -> {
                event[Field.ACTION] = "dossier.toewijzing.gewijzigd"
                activity.batchDocumentIds?.let {
                    event[Field.DOCUMENTEN] = it
                    event[Field.AANTAL] = it.size
                }
                event.zaak(activity.case)
                activity.assignee?.let { event[Field.TOEWIJZING] = toewijzing(it) }
                activity.team?.let { event.team(it) }
            }
            is TaskAssignmentChanged -> {
                event[Field.ACTION] = "taak.toewijzing.gewijzigd"
                activity.batchTaskIds?.let {
                    event[Field.TAKEN] = it
                    event[Field.AANTAL] = it.size
                }
                event.zaak(activity.case)
                activity.task?.let { event.task(it) }
                activity.assignee?.let { event[Field.TOEWIJZING] = toewijzing(it) }
                activity.team?.let { event.team(it) }
            }
            is InspectionOpened -> {
                event[Field.ACTION] = "inspectie.geopend"
                event.zaak(activity.case)
                event[Field.INSPECTIE_TAB] = inspectionTab(activity.tab)
                event[Field.TOEGEWEZEN_AAN] = activity.case?.let { toegewezenAan(it.assignee, principal) }
            }
            is InspectionTabOpened -> {
                event[Field.ACTION] = "inspectie.tab.geopend"
                event.zaak(activity.case)
                event[Field.INSPECTIE_TAB] = inspectionTab(activity.tab)
            }
            is InspectionPartViewed -> {
                event[Field.ACTION] = "inspectie.onderdeel.bekeken"
                event.zaak(activity.case)
                event[Field.ONDERDEEL] = onderdeel(activity.part)
                event[Field.INSPECTIE_TAB] = inspectionTab(activity.tab)
            }
            is InspectionLogsSearched -> {
                event[Field.ACTION] = "inspectie.logs.gezocht"
                event.zaak(activity.case)
                event[Field.PAGINA] = activity.page + 1
                activity.filter?.let { event[Field.LOG_FILTER] = logFilter(it) }
                activity.total?.let { event[Field.AANTAL_RESULTATEN] = it }
                event[Field.INSPECTIE_TAB] = inspectionTab(InspectionTab.LOGS)
            }
            is InspectionDocumentChanged -> {
                event[Field.ACTION] = "inspectie.document.gewijzigd"
                event.zaak(activity.case)
                val buildingBlock = activity.part is InspectionPart.BuildingBlock
                event[Field.INSPECTIE_TAB] =
                    if (buildingBlock) inspectionTab(InspectionTab.BUILDING_BLOCKS) else "document"
                event[Field.ONDERDEEL] = onderdeel(activity.part)
                activity.version?.let { event[Field.VERSIE] = mapOf("van" to it.from, "naar" to it.to) }
                activity.changedPaths?.let { event[Field.GEWIJZIGDE_PADEN] = it }
            }
            is InspectionVariableChanged -> {
                event[Field.ACTION] =
                    when (activity.change) {
                        Change.ADDED -> "inspectie.variabele.toegevoegd"
                        Change.CHANGED -> "inspectie.variabele.gewijzigd"
                        Change.REMOVED -> "inspectie.variabele.verwijderd"
                    }
                event.zaak(activity.case)
                event[Field.INSPECTIE_TAB] = inspectionTab(InspectionTab.PROCESSES)
                event[Field.ONDERDEEL] = onderdeel(activity.processInstance)
                event[Field.VARIABELE] = activity.variable
            }
            is ApplicationLogSearched -> {
                event[Field.ACTION] = "applicatielog.gezocht"
                activity.filter?.let { event[Field.LOG_FILTER] = logFilter(it) }
                event[Field.PAGINA] = activity.page + 1
                activity.total?.let { event[Field.AANTAL_RESULTATEN] = it }
            }
        }
    }

    /**
     * Once an activity named the action, the generic request fields only repeat it and are dropped.
     * `enrichment: partial` marks an event with a failed step.
     */
    fun complete(
        event: AuditEventBuilder,
        partial: Boolean,
    ) {
        if (event.text(Field.ACTION) !in GENERIC_ACTIONS) REQUEST_FIELDS.forEach(event::remove)
        if (partial) event[Field.ENRICHMENT] = PARTIAL
    }

    /** `object` is always about the case: the case document id, never a building block's. */
    protected fun AuditEventBuilder.zaak(case: CaseRef?) {
        case ?: return
        this[Field.OBJECT] =
            linkedMapOf("type" to "zaak", "id" to case.documentId, "case_definition" to case.caseDefinitionKey)
                .filterValues { it != null }
    }

    private fun AuditEventBuilder.task(task: TaskInfo) {
        this[Field.TASK] = task.name
        task.form?.let { this[Field.FORMULIER] = it }
    }

    private fun AuditEventBuilder.results(results: SearchResults) {
        this[Field.AANTAL_RESULTATEN] = results.total
        this[Field.GETOONDE_DOCUMENTEN] = results.documentIds
    }

    private fun AuditEventBuilder.team(team: TeamChange) {
        this[Field.TEAM] = mapOf("naar" to team.new)
    }

    private fun yesNo(value: Boolean) = if (value) "Ja" else "Nee"

    private fun result(outcome: Outcome) =
        when (outcome) {
            Outcome.SUCCESS -> "success"
            Outcome.DENIED -> "denied"
            Outcome.ERROR -> "error"
            Outcome.CLIENT_ERROR -> "client_error"
        }

    private fun inspectionTab(tab: InspectionTab) =
        when (tab) {
            InspectionTab.DOCUMENT -> "document-of-metadata"
            InspectionTab.PROCESSES -> "processen"
            InspectionTab.BUILDING_BLOCKS -> "bouwblokken"
            InspectionTab.ZGW -> "zgw"
            InspectionTab.LOGS -> "logs"
        }

    private fun onderdeel(part: InspectionPart): Map<String, Any?> =
        when (part) {
            is InspectionPart.BuildingBlock ->
                linkedMapOf(
                    "type" to "bouwblok",
                    "id" to part.documentId,
                    "naam" to part.key,
                ).filterValues { it != null }
            is InspectionPart.Document -> mapOf("type" to "document", "id" to part.documentId)
            is InspectionPart.ProcessInstance ->
                mapOf(
                    "type" to "procesinstantie",
                    "id" to part.id,
                    "naam" to part.definitionKey,
                )
            is InspectionPart.ZgwSection -> mapOf("type" to "zgw-sectie", "naam" to part.name)
        }

    private fun logFilter(filter: LogFilter): Map<String, Any?> {
        val map = linkedMapOf<String, Any?>()
        filter.level?.let { map["niveau"] = it }
        filter.after?.let { map["van"] = it }
        filter.before?.let { map["tot"] = it }
        map["bericht_bevat"] = filter.messageSearched
        filter.propertyKeys?.let { map["eigenschappen"] = it }
        return map
    }

    companion object {
        const val ID = "auditlog-nl"
        const val SOURCE = "gzac"
        const val ACTION_READ = "api.geraadpleegd"
        const val ACTION_WRITE = "api.gewijzigd"
        const val PARTIAL = "partial"
        private val GENERIC_ACTIONS = setOf(ACTION_READ, ACTION_WRITE)

        /** Generic fields that only describe a request with no activity; dropped once an activity sets the action. */
        val REQUEST_FIELDS = listOf(Field.ROUTE, Field.PATH_VARIABLES, Field.LABEL)
    }
}
