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

import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import com.ritense.valtimoplugins.audit.contract.succeeded
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.domain.TaskRef
import com.ritense.valtimoplugins.audit.service.AuditLookup
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

internal const val INSPECTION = "/api/management/v1/case/{caseId}"

/** Replaces a value that may contain personal data; the key shows the filter was used. */
const val MASKED = "***"

/** The case of [documentId]; a stub when the document is unknown but the id is a UUID; else null. */
fun AuditLookup.caseOrStub(documentId: String): CaseRef? =
    case(documentId) ?: documentId.takeIf { AuditLookup.isUuid(it) }?.let { CaseRef.stub(it) }

/** The task with the name that may be reported and the form of its process link. */
fun AuditLookup.taskInfo(
    task: TaskRef,
    taskNames: TaskNames,
): TaskInfo = TaskInfo(task, taskNames.literalName(task) ?: task.definitionKey, processLinkOfTask(task)?.form)

/** The building block an inspection request is about. */
internal fun buildingBlock(case: CaseRef) =
    InspectionPart.BuildingBlock(case.buildingBlockDocumentId, case.buildingBlockKey)

internal fun assigneeChange(
    previousAssignee: String?,
    knowPrevious: Boolean,
    newAssignee: String?,
) = AssigneeChange(
    knowPrevious,
    previousAssignee?.ifEmpty { null }.takeIf { knowPrevious },
    newAssignee?.ifEmpty { null },
)

internal fun JsonNode?.assignValue(name: String): String? = this?.get(name)?.takeIf { !it.isNull }?.asString()

internal fun Map<String, String>.variable(name: String): String = this[name] ?: error("No path variable '$name'")

/** Response JSON of a successful request, else null. */
fun AuditExchange.successResponse(objectMapper: ObjectMapper): JsonNode? =
    if (succeeded) response.json(objectMapper) else null

/** The 0-based `page` query parameter. */
fun AuditRequest.page(): Int = query("page")?.toIntOrNull() ?: 0

fun JsonNode.ids(field: String = "id"): List<String> =
    path("content").values().mapNotNull { row -> row.get(field)?.takeIf { it.isString }?.stringValue() }

fun JsonNode.totalElements(): Long? = get("totalElements")?.takeIf { it.isNumber }?.asLong()

fun JsonNode.text(field: String): String? = get(field)?.takeIf { it.isString }?.stringValue()

internal fun JsonNode.searchResults(ids: List<String> = ids()) = SearchResults(totalElements(), ids)
