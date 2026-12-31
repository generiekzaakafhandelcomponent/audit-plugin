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
import com.ritense.valtimoplugins.audit.contract.succeeded
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.service.AuditLookup
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/** The case inspection screen, and the search in GZAC's own application logs. */
@Component
@SkipComponentScan
class InspectionActivities(
    private val lookup: AuditLookup,
    private val sessions: InspectionSessions,
    private val objectMapper: ObjectMapper,
) {
    /**
     * Read routes of the case inspection. The first request of an inspection becomes [InspectionOpened].
     * The document and metadata tabs share one request: [InspectionTab.DOCUMENT].
     */
    fun read(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): Activity {
        val caseId = variables.variable("caseId")
        val case = lookup.caseOrStub(caseId)
        val sub = exchange.request.path.removePrefix("/api/management/v1/case/$caseId")
        val first = sessions.touch(exchange.authentication?.name.orEmpty(), case?.documentId ?: caseId)

        fun tabOpened(tab: InspectionTab) = if (first) InspectionOpened(case, tab) else InspectionTabOpened(case, tab)
        return when {
            sub.isEmpty() && case?.buildingBlockDocumentId != null ->
                InspectionPartViewed(case, InspectionTab.BUILDING_BLOCKS, buildingBlock(case))
            sub.isEmpty() -> tabOpened(InspectionTab.DOCUMENT)
            sub == "/processes" -> tabOpened(InspectionTab.PROCESSES)
            sub == "/building-blocks" -> tabOpened(InspectionTab.BUILDING_BLOCKS)
            sub == "/zgw" -> tabOpened(InspectionTab.ZGW)
            sub.startsWith("/process-instance/") -> {
                val processInstanceId = variables.variable("processInstanceId")
                InspectionPartViewed(case, InspectionTab.PROCESSES, processInstance(processInstanceId))
            }
            sub.startsWith("/zgw/") ->
                InspectionPartViewed(
                    case,
                    InspectionTab.ZGW,
                    InspectionPart.ZgwSection(sub.removePrefix("/zgw/").replace('/', '-')),
                )
            else ->
                InspectionLogsSearched(
                    case = case,
                    page = exchange.request.page(),
                    filter = exchange.request.json(objectMapper)?.let { logFilter(it) },
                    total = exchange.successResponse(objectMapper)?.totalElements(),
                )
        }
    }

    /** The document before an edit, to report the changed paths and versions afterwards. */
    fun documentBefore(variables: Map<String, String>): DocumentBefore {
        val caseId = variables.variable("caseId")
        val content = lookup.documentContent(caseId)
        return DocumentBefore(lookup.case(caseId), content?.json, content?.version)
    }

    /**
     * The case or a building-block document edited outside the process. Reports the changed JSON paths and
     * the versions before and after, never values.
     */
    fun documentChanged(
        exchange: AuditExchange,
        variables: Map<String, String>,
        before: DocumentBefore?,
    ): InspectionDocumentChanged {
        val caseId = variables.variable("caseId")
        val case = before?.case ?: lookup.caseOrStub(caseId)
        val part =
            if (case?.buildingBlockDocumentId != null) buildingBlock(case) else InspectionPart.Document(caseId)
        if (!exchange.succeeded || before == null) return InspectionDocumentChanged(case, part, null, null)
        val after = lookup.documentContent(caseId)
        return InspectionDocumentChanged(
            case = case,
            part = part,
            version = VersionChange(before.version, after?.version),
            changedPaths = JsonPaths.changed(parse(before.content), parse(after?.json)),
        )
    }

    /** A process variable added, changed or removed in the inspection: the variable name, never its value. */
    fun variableChanged(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ) = InspectionVariableChanged(
        case = lookup.caseOrStub(variables.variable("caseId")),
        change =
            when (exchange.request.method) {
                "POST" -> Change.ADDED
                "PUT" -> Change.CHANGED
                else -> Change.REMOVED
            },
        processInstance = processInstance(variables.variable("processInstanceId")),
        variable = variables["name"] ?: exchange.request.json(objectMapper)?.text("name"),
    )

    /**
     * A search in GZAC's own application logs (admin Logging screen). Not the Logboek Dataverwerkingen,
     * which GZAC does not have. The search text and property values are never included.
     */
    fun applicationLogSearched(exchange: AuditExchange) =
        ApplicationLogSearched(
            page = exchange.request.page(),
            filter = exchange.request.json(objectMapper)?.let { logFilter(it) },
            total = exchange.successResponse(objectMapper)?.totalElements(),
        )

    private fun processInstance(id: String) =
        InspectionPart.ProcessInstance(id, lookup.processDefinitionKeyOfInstance(id))

    private fun parse(json: String?): JsonNode? = json?.let { objectMapper.readTree(it) }

    class DocumentBefore(
        val case: CaseRef?,
        val content: String?,
        val version: Long?,
    )

    companion object {
        /** Level and period as given; for the search text and properties only whether and which keys were used. */
        fun logFilter(body: JsonNode): LogFilter =
            LogFilter(
                level = body.text("level"),
                after = body.get("afterTimestamp")?.takeIf { !it.isNull }?.asString(),
                before = body.get("beforeTimestamp")?.takeIf { !it.isNull }?.asString(),
                messageSearched = !body.text("likeFormattedMessage").isNullOrBlank(),
                propertyKeys =
                    (body.get("additionalProperties") ?: body.get("properties"))
                        ?.values()
                        ?.mapNotNull { it.text("key") }
                        ?.takeIf { it.isNotEmpty() },
            )
    }
}
