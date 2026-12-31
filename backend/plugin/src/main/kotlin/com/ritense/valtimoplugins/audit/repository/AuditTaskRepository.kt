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

package com.ritense.valtimoplugins.audit.repository

import com.ritense.valtimo.operaton.domain.OperatonTask
import com.ritense.valtimoplugins.audit.domain.TaskRef
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param

interface AuditTaskRepository : Repository<OperatonTask, String> {
    /** A running task with the business key of its process instance. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.TaskRef(
            t.id, t.name, t.taskDefinitionKey, t.assignee, p.id, t.processDefinition.id, p.businessKey
        )
        FROM OperatonTask t
        LEFT JOIN t.processInstance p
        WHERE t.id = :taskId
        """,
    )
    fun findRunningTask(
        @Param("taskId") taskId: String,
    ): TaskRef?

    /** A completed task from history, with the business key of its process instance. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.TaskRef(
            h.id, h.name, h.taskDefinitionKey, h.assignee, h.processInstanceId, h.processDefinitionId, p.businessKey
        )
        FROM OperatonHistoricTaskInstance h
        LEFT JOIN OperatonHistoricProcessInstance p ON p.id = h.processInstanceId
        WHERE h.id = :taskId
        """,
    )
    fun findHistoricTask(
        @Param("taskId") taskId: String,
    ): TaskRef?

    fun existsById(taskId: String): Boolean
}
