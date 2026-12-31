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

package com.ritense.valtimoplugins.audit.service

import com.ritense.case.domain.CaseTabType
import com.ritense.document.repository.SearchFieldRepository
import com.ritense.formflow.domain.instance.FormFlowInstanceId
import com.ritense.formflow.repository.FormFlowInstanceRepository
import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.domain.DocumentContent
import com.ritense.valtimoplugins.audit.domain.FormRef
import com.ritense.valtimoplugins.audit.domain.ProcessLinkRef
import com.ritense.valtimoplugins.audit.domain.TabRef
import com.ritense.valtimoplugins.audit.domain.TaskRef
import com.ritense.valtimoplugins.audit.repository.AuditCaseTabRepository
import com.ritense.valtimoplugins.audit.repository.AuditDocumentRepository
import com.ritense.valtimoplugins.audit.repository.AuditProcessInstanceRepository
import com.ritense.valtimoplugins.audit.repository.AuditProcessLinkRepository
import com.ritense.valtimoplugins.audit.repository.AuditTaskRepository
import com.ritense.valtimoplugins.audit.repository.CaseRow
import org.semver4j.Semver
import org.springframework.stereotype.Service
import java.util.UUID

/**
 * Answers what [com.ritense.valtimoplugins.audit.activity.ValtimoActivities] asks about cases, tasks, tabs and forms, one query per question.
 *
 * Reads through repositories, never through Valtimo services: those check permissions, and some
 * publish outbox events of their own. Reading a document through `DocumentService` records a
 * `DocumentViewed`, which in an audit trail would claim the user looked at it.
 */
@Service
@SkipComponentScan
class AuditLookup(
    private val documentRepository: AuditDocumentRepository,
    private val caseTabRepository: AuditCaseTabRepository,
    private val taskRepository: AuditTaskRepository,
    private val processInstanceRepository: AuditProcessInstanceRepository,
    private val processLinkRepository: AuditProcessLinkRepository,
    private val formFlowInstanceRepository: FormFlowInstanceRepository,
    private val searchFieldRepository: SearchFieldRepository,
) {
    /** The case a document belongs to. A building-block document resolves to its case. Null when unknown. */
    fun case(documentId: String): CaseRef? = uuid(documentId)?.let { documentRepository.findCase(it) }?.toCase()

    /** A running task, or a completed one from history. */
    fun task(taskId: String): TaskRef? =
        taskRepository.findRunningTask(taskId) ?: taskRepository.findHistoricTask(taskId)

    fun isTaskRunning(taskId: String): Boolean = taskRepository.existsById(taskId)

    /** The document of a process instance: its business key, else the process-document link. */
    fun documentIdOfProcessInstance(processInstanceId: String): String? =
        processInstanceRepository.findBusinessKey(processInstanceId)?.takeIf { isUuid(it) }
            ?: processInstanceRepository.findLinkedDocumentIds(processInstanceId).firstOrNull()?.toString()

    /** The case of a task, through its process instance. */
    fun caseOfTask(task: TaskRef): CaseRef? {
        val documentId =
            task.businessKey?.takeIf { isUuid(it) }
                ?: task.processInstanceId?.let { documentIdOfProcessInstance(it) }
                ?: return null
        return case(documentId)
    }

    fun processDefinitionKeyOfInstance(processInstanceId: String): String? =
        processInstanceRepository.findProcessDefinitionKey(processInstanceId)

    fun tab(
        case: CaseRef,
        tabKey: String,
    ): TabRef? {
        val key = case.caseDefinitionKey ?: return null
        val versionTag = case.versionTag() ?: return null
        return caseTabRepository.findTab(key, versionTag, tabKey)
    }

    /** The tab of a case with the given type and content key, e.g. a FORMIO tab showing form `contentKey`. */
    fun tabByContent(
        case: CaseRef,
        type: String,
        contentKey: String,
    ): TabRef? {
        val key = case.caseDefinitionKey ?: return null
        val versionTag = case.versionTag() ?: return null
        val tabType = CaseTabType.entries.firstOrNull { it.name == type } ?: return null
        return caseTabRepository.findTabsByContent(key, versionTag, tabType, contentKey).firstOrNull()
    }

    /** Form definition name and JSON of a form process link. */
    fun formOfProcessLink(processLinkId: String): FormRef? =
        uuid(processLinkId)?.let { processLinkRepository.findForm(it) }

    /** Process link type and form name of the user task link for a task. */
    fun processLinkOfTask(task: TaskRef): ProcessLinkRef? {
        val processDefinitionId = task.processDefinitionId ?: return null
        val activityId = task.definitionKey ?: return null
        return processLinkRepository.findLinks(processDefinitionId, activityId, USER_TASK_ACTIVITY_TYPES).firstOrNull()
    }

    /** Task id stored on a form-flow instance. */
    fun taskOfFormFlowInstance(formFlowInstanceId: String): String? {
        if (!isUuid(formFlowInstanceId)) return null
        return formFlowInstanceRepository
            .findById(FormFlowInstanceId.existingId(formFlowInstanceId))
            .orElse(null)
            ?.getAdditionalProperties()
            ?.get(TASK_INSTANCE_ID)
            ?.toString()
    }

    /** JSON content and version of a document. Content stays in memory: only changed paths are emitted. */
    fun documentContent(documentId: String): DocumentContent? =
        uuid(documentId)?.let { documentRepository.findContent(it) }

    /** Search field keys of a case definition whose values come from a fixed list (dropdowns, booleans). */
    fun enumeratedSearchFields(caseDefinitionKey: String): Set<String> =
        searchFieldRepository
            .findAllByIdCaseDefinitionKeyOrderByOrder(caseDefinitionKey)
            .filter { it.fieldType?.name in ENUMERATED_FIELD_TYPES || it.dataType?.name == BOOLEAN }
            .map { it.key }
            .toSet()

    private fun CaseRow.toCase(): CaseRef {
        val own = CaseRef(documentId.toString(), blueprintKey, blueprintVersionTag.toString(), assignee, version)
        if (blueprintType != BlueprintType.BUILDING_BLOCK) return own
        val case =
            caseDocumentId?.let {
                CaseRef(it.toString(), caseBlueprintKey, caseBlueprintVersionTag?.toString(), caseAssignee, caseVersion)
            } ?: own
        return case.copy(buildingBlockDocumentId = documentId.toString(), buildingBlockKey = blueprintKey)
    }

    private fun CaseRef.versionTag(): Semver? = caseDefinitionVersionTag?.let { Semver.parse(it) }

    companion object {
        private val UUID_PATTERN =
            Regex("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$")
        private val ENUMERATED_FIELD_TYPES = setOf("SINGLE_SELECT_DROPDOWN", "MULTI_SELECT_DROPDOWN")
        private const val BOOLEAN = "BOOLEAN"
        private const val TASK_INSTANCE_ID = "taskInstanceId"
        private val USER_TASK_ACTIVITY_TYPES =
            ActivityTypeWithEventName.entries.filter { it.name.startsWith("USER_TASK") }

        fun isUuid(value: String?): Boolean = value != null && UUID_PATTERN.matches(value)

        private fun uuid(value: String): UUID? = if (isUuid(value)) UUID.fromString(value) else null
    }
}
