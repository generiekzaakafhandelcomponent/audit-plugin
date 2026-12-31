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
import com.ritense.valtimoplugins.audit.contract.status
import com.ritense.valtimoplugins.audit.contract.succeeded
import com.ritense.valtimoplugins.audit.domain.TaskRef
import com.ritense.valtimoplugins.audit.request.Outcome
import com.ritense.valtimoplugins.audit.service.AuditLookup
import org.springframework.stereotype.Component
import tools.jackson.databind.ObjectMapper

/** Task lists, opening and completing a task, and task assignment. */
@Component
@SkipComponentScan
class TaskActivities(
    private val lookup: AuditLookup,
    private val taskNames: TaskNames,
    private val userNames: UserNames,
    private val formChoices: FormChoices,
    private val objectMapper: ObjectMapper,
) {
    /** The global task list or the task list of a case definition. Filter values are masked except the assignee filter. */
    fun list(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): TaskListViewed {
        val body = exchange.request.json(objectMapper)
        val filter = linkedMapOf<String, Any?>()
        exchange.request.query("filter")?.let { filter["assigneeFilter"] = it.uppercase() }
        body?.let { filter.putAll(CaseActivities.filter(it, emptySet())) }
        return TaskListViewed(
            caseDefinition = variables["caseDefinitionName"] ?: body?.text("caseDefinitionKey"),
            page = exchange.request.page(),
            filter = filter,
            results =
                exchange.successResponse(objectMapper)?.let { response ->
                    response.searchResults(
                        response
                            .path("content")
                            .values()
                            .mapNotNull { it.text("caseDocumentId") ?: it.text("businessKey") }
                            .filter { AuditLookup.isUuid(it) }
                            .distinct(),
                    )
                },
        )
    }

    /**
     * A task opened. Formio tasks opened from the case detail page make no request (their forms are
     * prefetched), so those are only seen when intermediate save is enabled.
     */
    fun opened(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): TaskOpened? {
        val taskId =
            variables["taskId"]
                ?: variables["formFlowInstanceId"]?.let { lookup.taskOfFormFlowInstance(it) }
                ?: exchange.request.query("taskInstanceId")
                ?: return null
        // No intermediate submission yet: the task was opened all the same.
        val outcome =
            Outcome.SUCCESS.takeIf {
                exchange.request.path.endsWith("/intermediate/submission") && exchange.status == NOT_FOUND
            }
        val task = lookup.task(taskId) ?: return TaskOpened(null, null, outcome)
        return TaskOpened(lookup.caseOfTask(task), lookup.taskInfo(task, taskNames), outcome)
    }

    /** The task before it is completed: a completed task leaves the runtime tables. Null for a start form. */
    fun completedBefore(
        request: AuditRequest,
        variables: Map<String, String>,
    ): TaskRef? {
        val taskId =
            variables["taskId"]
                ?: request.query("taskInstanceId")
                ?: variables["formFlowInstanceId"]?.let { lookup.taskOfFormFlowInstance(it) }
                ?: return null
        return lookup.task(taskId) ?: TaskRef(taskId, null, null, null, null, null, null)
    }

    /**
     * A task form submitted, or a form-flow step that completed its task. The choices are the chosen values
     * of choice fields only. A start form (no task) becomes [FormSubmitted].
     */
    fun completed(
        exchange: AuditExchange,
        variables: Map<String, String>,
        before: TaskRef?,
    ): Activity? {
        val formFlowStep = variables.containsKey("stepInstanceId")
        if (before == null) {
            if (formFlowStep) return null
            return FormSubmitted(
                case = exchange.request.query("documentId")?.let { lookup.caseOrStub(it) },
                form = variables["processLinkId"]?.let { lookup.formOfProcessLink(it)?.name },
            )
        }
        // A form-flow step only completes the task on some steps.
        if (formFlowStep && (!exchange.succeeded || lookup.isTaskRunning(before.id))) return null
        return TaskCompleted(
            case = lookup.caseOfTask(before),
            task = before.takeIf { it.definitionKey != null }?.let { lookup.taskInfo(it, taskNames) },
            choices = choices(exchange, variables),
        )
    }

    /** The task before an assignment: its current assignee. */
    fun assignmentBefore(variables: Map<String, String>): TaskRef? = variables["taskId"]?.let { lookup.task(it) }

    /** Claim, assign to someone else, or unassign a task; also the batch assign. */
    fun assignment(
        exchange: AuditExchange,
        variables: Map<String, String>,
        before: TaskRef?,
    ): TaskAssignmentChanged {
        val taskId = variables["taskId"]
        val unassign = exchange.request.path.endsWith("/unassign")
        val body = if (unassign) null else exchange.request.json(objectMapper)
        val batch =
            if (taskId == null) {
                body
                    ?.get("tasksIds")
                    ?.values()
                    ?.map { it.asString() }
                    .orEmpty()
            } else {
                null
            }
        val single = before.takeIf { taskId != null }
        val assignee = if (unassign) "" else body.assignValue("assignee")
        val team = if (unassign) null else body.assignValue("assignedTeamKey")
        return TaskAssignmentChanged(
            case = single?.let { lookup.caseOfTask(it) },
            task = single?.let { lookup.taskInfo(it, taskNames) },
            batchTaskIds = batch,
            assignee = assignee?.let { assigneeChange(before?.assignee, before != null, userNames.usernameOrId(it)) },
            team = team?.let { TeamChange(it.ifEmpty { null }) },
        )
    }

    private fun choices(
        exchange: AuditExchange,
        variables: Map<String, String>,
    ): Map<String, Any>? {
        if (!exchange.succeeded || !exchange.request.path.endsWith("/form/submission")) return null
        val form = lookup.formOfProcessLink(variables.variable("processLinkId"))
        val submission = exchange.request.json(objectMapper)
        if (form?.definition == null || submission == null) return null
        return formChoices.outcome(form.definition, submission).takeIf { it.isNotEmpty() }
    }

    companion object {
        private const val NOT_FOUND = 404
    }
}
