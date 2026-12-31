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
import com.ritense.valtimoplugins.audit.domain.TaskRef
import org.operaton.bpm.engine.RepositoryService
import org.operaton.bpm.model.bpmn.instance.FlowElement
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/**
 * Task name only when the BPMN name is a literal: an expression such as `${taakTitel}` could
 * resolve to personal data. The definition key is always emitted instead.
 */
@Component
@SkipComponentScan
class TaskNames(
    private val repositoryService: ObjectProvider<RepositoryService>,
) {
    fun literalName(task: TaskRef): String? {
        val name = task.name ?: return null
        val processDefinitionId = task.processDefinitionId ?: return null
        val definitionKey = task.definitionKey ?: return null
        val model = repositoryService.ifAvailable?.getBpmnModelInstance(processDefinitionId) ?: return null
        val declared = model.getModelElementById<FlowElement>(definitionKey)?.name ?: return null
        return name.takeUnless { '$' in declared || '#' in declared }
    }
}
