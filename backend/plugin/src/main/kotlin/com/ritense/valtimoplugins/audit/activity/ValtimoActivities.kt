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
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.domain.TaskRef
import com.ritense.valtimoplugins.audit.request.RequestRule
import com.ritense.valtimoplugins.audit.request.RequestSelector
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.http.server.PathContainer
import org.springframework.stereotype.Component

/**
 * Reads what a request did in Valtimo terms: an [Activity] with ids and enumerated values. Shared by the
 * contracts, so none of them has to know Valtimo's routes and bodies. Call [before] from
 * `AuditContract.before`, keep its result in the contract's before-state, and pass it to [recognize] from
 * `AuditContract.render`. Keeps nothing per request itself.
 */
@Component
@SkipComponentScan
class ValtimoActivities(
    private val cases: CaseActivities,
    private val tasks: TaskActivities,
    private val inspection: InspectionActivities,
) {
    private val routes =
        listOf(
            route(
                "POST /api/v1/case/{caseDefinitionName}/search",
                "POST /api/v1/document-definition/{caseDefinitionName}/search",
                "POST /api/v1/case-definition-group/{groupKey}/search",
            ) { exchange, variables, _ -> cases.list(exchange, variables) },
            route(
                "POST /api/v3/task",
                "POST /api/v1/document-definition/{caseDefinitionName}/task/search",
            ) { exchange, variables, _ -> tasks.list(exchange, variables) },
            route("GET /api/v1/document/{documentId}/tab") { _, variables, _ -> cases.opened(variables) },
            route(
                "GET /api/v1/document/{documentId}/widget-tab/{tabKey}",
                "GET /api/v1/document/{documentId}/external-plugin-tab/{tabKey}",
                "GET /api/v1/process-link/form-definition/{formKey}",
                "GET /api/v1/process-document/instance/document/{documentId}/audit",
                "GET /api/v2/zaken-api/document/{documentId}/files",
                "GET /api/v1/document/{documentId}/note",
                "GET /api/v1/process-document/case/{documentId}/process-instance/{processInstanceId}/timers",
            ) { exchange, variables, _ -> cases.tabOpened(exchange, variables) },
            route(
                "GET /api/v1/documenten-api-preview/{pluginConfigurationId}/preview/{caseDocumentId}/{documentId}",
                "GET /api/v1/zaken-api/{pluginConfigurationId}/case-document/{caseDocumentId}/files/{documentId}/download",
                "GET /api/v1/documenten-api/{pluginConfigurationId}/files/{documentId}/download",
            ) { exchange, variables, _ -> cases.documentOpened(exchange, variables) },
            route("POST /api/v1/document/{documentId}/note") { _, variables, _ -> cases.noteAdded(variables) },
            route(
                "POST /api/v1/document/{documentId}/assign",
                "POST /api/v1/document/{documentId}/unassign",
                "POST /api/v1/document/assign",
                before = { _, variables -> cases.assignmentBefore(variables) },
            ) { exchange, variables, before -> cases.assignment(exchange, variables, before as CaseRef?) },
            route(
                "GET /api/v2/process-link/task/{taskId}",
                "GET /api/v1/form-flow/instance/{formFlowInstanceId}",
                "GET /api/v1/form/view-model/user-task",
                "GET /api/v1/form/intermediate/submission",
            ) { exchange, variables, _ -> tasks.opened(exchange, variables) },
            route(
                "POST /api/v1/process-link/{processLinkId}/form/submission",
                "POST /api/v1/process-link/url/{processLinkId}",
                "POST /api/v1/process-link/{processLinkId}/external-plugin-task-form/submission",
                "POST /api/v1/form/view-model/submit/user-task",
                "POST /api/v1/task/{taskId}/complete",
                "POST /api/v1/form-flow/instance/{formFlowInstanceId}/step/instance/{stepInstanceId}",
                before = { request, variables -> tasks.completedBefore(request, variables) },
            ) { exchange, variables, before -> tasks.completed(exchange, variables, before as TaskRef?) },
            route(
                "POST /api/v1/task/{taskId}/assign",
                "POST /api/v1/task/{taskId}/unassign",
                "POST /api/v1/task/assign/batch-assign",
                before = { _, variables -> tasks.assignmentBefore(variables) },
            ) { exchange, variables, before -> tasks.assignment(exchange, variables, before as TaskRef?) },
            route(
                "GET $INSPECTION",
                "GET $INSPECTION/processes",
                "GET $INSPECTION/process-instance/{processInstanceId}/xml",
                "GET $INSPECTION/building-blocks",
                "POST $INSPECTION/logs",
                "GET $INSPECTION/zgw",
                "GET $INSPECTION/zgw/zaakdetails",
                "GET $INSPECTION/zgw/zaakdetails/object",
                "GET $INSPECTION/zgw/zaakobject/resolve",
            ) { exchange, variables, _ -> inspection.read(exchange, variables) },
            route(
                "PUT $INSPECTION",
                before = { _, variables -> inspection.documentBefore(variables) },
            ) { exchange, variables, before ->
                inspection.documentChanged(exchange, variables, before as InspectionActivities.DocumentBefore?)
            },
            route(
                "POST $INSPECTION/process-instance/{processInstanceId}/variables",
                "PUT $INSPECTION/process-instance/{processInstanceId}/variables/{name}",
                "DELETE $INSPECTION/process-instance/{processInstanceId}/variables/{name}",
            ) { exchange, variables, _ -> inspection.variableChanged(exchange, variables) },
            route("POST /api/management/v1/logging") { exchange, _, _ -> inspection.applicationLogSearched(exchange) },
        )

    /**
     * Reads the state the request may change, e.g. the current assignee. Call it from `AuditContract.before`
     * and pass the result to [recognize]. Null when the request needs no such state. Never throws: a failed
     * read is kept in the result and makes [recognize] throw.
     */
    fun before(request: AuditRequest): ActivityBefore? {
        val (route, variables) = match(request) ?: return null
        val read = route.before ?: return null
        return try {
            ActivityBefore(read(request, variables))
        } catch (e: Exception) {
            logger.warn {
                "Reading the state before ${request.method} ${request.path} failed: ${e.javaClass.simpleName}"
            }
            logger.debug(e) { "Reading the state before the request failed" }
            ActivityBefore(null, failed = true)
        }
    }

    /**
     * What the request did, or null when it is not a Valtimo action this class knows. [before] is what
     * [before] returned for this request. Throws when it cannot be read, e.g. a lookup fails or [before]
     * failed; the contract then marks the event partial. Runs its lookups on every call: call it once per
     * request, and hand the activity on, e.g. to `AuditlogContract.renderRecognized`.
     */
    fun recognize(
        exchange: AuditExchange,
        before: ActivityBefore?,
    ): Activity? {
        val (route, variables) = match(exchange.request) ?: return null
        check(before?.failed != true) { "Reading the state before the request failed" }
        return route.recognize(exchange, variables, before?.state)
    }

    private fun match(request: AuditRequest): Pair<Route, Map<String, String>>? {
        val path = PathContainer.parsePath(request.path)
        routes.forEach { route ->
            route.rules.firstOrNull { it.matches(request.method, path) }?.let { rule ->
                return route to
                    rule.pattern
                        .matchAndExtract(path)
                        ?.uriVariables
                        .orEmpty()
            }
        }
        return null
    }

    private class Route(
        val rules: List<RequestRule>,
        val before: ((AuditRequest, Map<String, String>) -> Any?)?,
        val recognize: (AuditExchange, Map<String, String>, Any?) -> Activity?,
    )

    companion object {
        private val logger = KotlinLogging.logger {}

        private fun route(
            vararg rules: String,
            before: ((AuditRequest, Map<String, String>) -> Any?)? = null,
            recognize: (AuditExchange, Map<String, String>, Any?) -> Activity?,
        ) = Route(rules.map(RequestSelector::parse), before, recognize)
    }
}
