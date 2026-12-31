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

import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.request.Outcome

/**
 * What a request did, in Valtimo terms, as read by [ValtimoActivities]. No field names and no language:
 * each contract words it. Ids, keys and enumerated values only, never personal data.
 *
 * Sealed on purpose: contracts render activities in an exhaustive `when`, so a new activity shows
 * every contract that must decide what to do with it.
 */
sealed interface Activity {
    /** The case the activity is about; possibly a stub ([CaseRef.known] false) with only the document id. */
    val case: CaseRef? get() = null

    /** Replaces the outcome derived from the HTTP status, e.g. a 404 that means "no draft yet". */
    val outcome: Outcome? get() = null
}

/** A case list opened, paged, filtered or searched. */
data class CaseListViewed(
    val caseDefinition: String?,
    val caseDefinitionGroup: String?,
    /** 0-based, as requested. */
    val page: Int,
    /** Filter keys with enumerated values; free text masked. Null when the request had no body. */
    val filter: Map<String, Any?>?,
    /** Null unless the request succeeded. */
    val results: SearchResults?,
) : Activity

/** The global task list, or the task list of a case definition. */
data class TaskListViewed(
    val caseDefinition: String?,
    /** 0-based, as requested. */
    val page: Int,
    val filter: Map<String, Any?>,
    /** Null unless the request succeeded; the document ids are the cases of the shown tasks. */
    val results: SearchResults?,
) : Activity

/** The case detail page. */
data class CaseOpened(
    override val case: CaseRef?,
) : Activity

/** The request that loads a tab's content. */
data class TabOpened(
    override val case: CaseRef?,
    val tab: TabInfo,
) : Activity

/** Preview or download of a Documenten API document. */
data class DocumentOpened(
    override val case: CaseRef?,
    val documentId: String?,
    /** The file name Valtimo sends with the download. */
    val fileName: String?,
) : Activity

/** A note added to a case; never its text. */
data class NoteAdded(
    override val case: CaseRef?,
) : Activity

/** A task opened. [task] is null when the task could not be found. */
data class TaskOpened(
    override val case: CaseRef?,
    val task: TaskInfo?,
    override val outcome: Outcome? = null,
) : Activity

/** A task form submitted, or a form-flow step that completed its task. */
data class TaskCompleted(
    override val case: CaseRef?,
    val task: TaskInfo?,
    /** Chosen options of choice fields by label: a [String], or a [Boolean] for a checkbox. Null when none. */
    val choices: Map<String, Any>?,
) : Activity

/** A start form (no task) submitted. */
data class FormSubmitted(
    override val case: CaseRef?,
    val form: String?,
) : Activity

/** Claim, assign, unassign or batch assign of cases. */
data class CaseAssignmentChanged(
    override val case: CaseRef?,
    /** Set for the batch assign, which has no single case. */
    val batchDocumentIds: List<String>?,
    val assignee: AssigneeChange?,
    val team: TeamChange?,
) : Activity

/** Claim, assign, unassign or batch assign of tasks. */
data class TaskAssignmentChanged(
    override val case: CaseRef?,
    val task: TaskInfo?,
    /** Set for the batch assign, which has no single task. */
    val batchTaskIds: List<String>?,
    val assignee: AssigneeChange?,
    val team: TeamChange?,
) : Activity

/** The first request of a case inspection by this actor within the session window. */
data class InspectionOpened(
    override val case: CaseRef?,
    val tab: InspectionTab,
) : Activity

/** A later tab of a case inspection. */
data class InspectionTabOpened(
    override val case: CaseRef?,
    val tab: InspectionTab,
) : Activity

/** One part of the inspection looked at: a building block, process instance or ZGW section. */
data class InspectionPartViewed(
    override val case: CaseRef?,
    val tab: InspectionTab,
    val part: InspectionPart,
) : Activity

/** The logs of a case searched in the inspection. */
data class InspectionLogsSearched(
    override val case: CaseRef?,
    /** 0-based, as requested. */
    val page: Int,
    val filter: LogFilter?,
    /** Null unless the request succeeded and the response had a total. */
    val total: Long?,
) : Activity

/** The case or a building-block document edited in the inspection. Changed paths and versions, never values. */
data class InspectionDocumentChanged(
    override val case: CaseRef?,
    /** [InspectionPart.BuildingBlock] or [InspectionPart.Document]. */
    val part: InspectionPart,
    /** Null unless the request succeeded and the document could be read before it. */
    val version: VersionChange?,
    val changedPaths: List<String>?,
) : Activity

/** A process variable added, changed or removed in the inspection; the name, never the value. */
data class InspectionVariableChanged(
    override val case: CaseRef?,
    val change: Change,
    val processInstance: InspectionPart.ProcessInstance,
    val variable: String?,
) : Activity

/** A search in GZAC's own application logs (admin Logging screen). */
data class ApplicationLogSearched(
    /** 0-based, as requested. */
    val page: Int,
    val filter: LogFilter?,
    /** Null unless the request succeeded and the response had a total. */
    val total: Long?,
) : Activity
