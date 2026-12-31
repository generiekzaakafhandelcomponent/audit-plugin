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

import com.ritense.valtimoplugins.audit.domain.TaskRef

/** A page of search results: the total and the case document ids shown. */
data class SearchResults(
    val total: Long?,
    val documentIds: List<String>,
)

/**
 * A task as it may be reported. [name] is the literal BPMN name, else the definition key: an
 * expression name could resolve to personal data, so never report [ref]'s raw name.
 */
data class TaskInfo(
    val ref: TaskRef,
    val name: String?,
    /** Form name or form-flow definition key of the task's process link. */
    val form: String?,
)

/** Previous and new assignee as usernames, `null` meaning unassigned. */
data class AssigneeChange(
    /** False when the state before the request could not be read: [previous] is then unknown. */
    val previousKnown: Boolean,
    val previous: String?,
    val new: String?,
)

/** The new team, `null` meaning no team. */
data class TeamChange(
    val new: String?,
)

data class VersionChange(
    val from: Long?,
    val to: Long?,
)

enum class Change { ADDED, CHANGED, REMOVED }

/** The tabs of the case inspection screen. The document and metadata tabs share one request: [DOCUMENT]. */
enum class InspectionTab { DOCUMENT, PROCESSES, BUILDING_BLOCKS, ZGW, LOGS }

/** The part of a case an inspection request is about. */
sealed interface InspectionPart {
    data class BuildingBlock(
        val documentId: String?,
        val key: String?,
    ) : InspectionPart

    data class Document(
        val documentId: String,
    ) : InspectionPart

    data class ProcessInstance(
        val id: String,
        val definitionKey: String?,
    ) : InspectionPart

    /** E.g. `zaakdetails-object`. */
    data class ZgwSection(
        val name: String,
    ) : InspectionPart
}

/** A log search: level and period as given; for the text and properties only whether and which keys were used. */
data class LogFilter(
    val level: String?,
    val after: String?,
    val before: String?,
    val messageSearched: Boolean,
    val propertyKeys: List<String>?,
)
