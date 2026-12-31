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

package com.ritense.valtimoplugins.audit.autoconfiguration

import com.ritense.document.repository.SearchFieldRepository
import com.ritense.formflow.repository.FormFlowInstanceRepository
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimoplugins.audit.activity.CaseActivities
import com.ritense.valtimoplugins.audit.activity.FormChoices
import com.ritense.valtimoplugins.audit.activity.InspectionActivities
import com.ritense.valtimoplugins.audit.activity.InspectionSessions
import com.ritense.valtimoplugins.audit.activity.TaskActivities
import com.ritense.valtimoplugins.audit.activity.TaskNames
import com.ritense.valtimoplugins.audit.activity.UserNames
import com.ritense.valtimoplugins.audit.activity.ValtimoActivities
import com.ritense.valtimoplugins.audit.repository.AuditCaseTabRepository
import com.ritense.valtimoplugins.audit.repository.AuditDocumentRepository
import com.ritense.valtimoplugins.audit.repository.AuditProcessInstanceRepository
import com.ritense.valtimoplugins.audit.repository.AuditProcessLinkRepository
import com.ritense.valtimoplugins.audit.repository.AuditTaskRepository
import com.ritense.valtimoplugins.audit.service.AuditLookup
import org.operaton.bpm.engine.RepositoryService
import org.springframework.beans.factory.ObjectProvider
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean
import org.springframework.data.jpa.repository.config.EnableJpaRepositories
import tools.jackson.databind.ObjectMapper

/** [ValtimoActivities], which the contracts use to read what a request did, and the lookups behind it. */
@AutoConfiguration
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableJpaRepositories(basePackageClasses = [AuditDocumentRepository::class])
class AuditActivityConfiguration {
    @Bean
    @ConditionalOnMissingBean(AuditLookup::class)
    fun auditLookup(
        documentRepository: AuditDocumentRepository,
        caseTabRepository: AuditCaseTabRepository,
        taskRepository: AuditTaskRepository,
        processInstanceRepository: AuditProcessInstanceRepository,
        processLinkRepository: AuditProcessLinkRepository,
        formFlowInstanceRepository: FormFlowInstanceRepository,
        searchFieldRepository: SearchFieldRepository,
    ): AuditLookup =
        AuditLookup(
            documentRepository,
            caseTabRepository,
            taskRepository,
            processInstanceRepository,
            processLinkRepository,
            formFlowInstanceRepository,
            searchFieldRepository,
        )

    @Bean
    @ConditionalOnMissingBean(TaskNames::class)
    fun auditTaskNames(repositoryService: ObjectProvider<RepositoryService>): TaskNames = TaskNames(repositoryService)

    @Bean
    @ConditionalOnMissingBean(UserNames::class)
    fun auditUserNames(userManagementService: ObjectProvider<UserManagementService>): UserNames =
        UserNames(userManagementService)

    @Bean
    @ConditionalOnMissingBean(FormChoices::class)
    fun auditFormChoices(objectMapper: ObjectMapper): FormChoices = FormChoices(objectMapper)

    /** Who opened which case when, across requests: state of this replica, so a bean. */
    @Bean
    @ConditionalOnMissingBean(InspectionSessions::class)
    fun auditInspectionSessions(): InspectionSessions = InspectionSessions()

    @Bean
    @ConditionalOnMissingBean(CaseActivities::class)
    fun auditCaseActivities(
        lookup: AuditLookup,
        userNames: UserNames,
        objectMapper: ObjectMapper,
    ): CaseActivities = CaseActivities(lookup, userNames, objectMapper)

    @Bean
    @ConditionalOnMissingBean(TaskActivities::class)
    fun auditTaskActivities(
        lookup: AuditLookup,
        taskNames: TaskNames,
        userNames: UserNames,
        formChoices: FormChoices,
        objectMapper: ObjectMapper,
    ): TaskActivities = TaskActivities(lookup, taskNames, userNames, formChoices, objectMapper)

    @Bean
    @ConditionalOnMissingBean(InspectionActivities::class)
    fun auditInspectionActivities(
        lookup: AuditLookup,
        sessions: InspectionSessions,
        objectMapper: ObjectMapper,
    ): InspectionActivities = InspectionActivities(lookup, sessions, objectMapper)

    @Bean
    @ConditionalOnMissingBean(ValtimoActivities::class)
    fun auditValtimoActivities(
        cases: CaseActivities,
        tasks: TaskActivities,
        inspection: InspectionActivities,
    ): ValtimoActivities = ValtimoActivities(cases, tasks, inspection)
}
