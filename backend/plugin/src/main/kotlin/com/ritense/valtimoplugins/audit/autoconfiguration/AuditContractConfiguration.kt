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

import com.ritense.valtimoplugins.audit.activity.ValtimoActivities
import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditContracts
import com.ritense.valtimoplugins.audit.contract.auditlog.AuditlogContract
import com.ritense.valtimoplugins.audit.contract.english.EnglishContract
import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.AutoConfiguration
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication
import org.springframework.context.annotation.Bean

/**
 * The built-in contracts and the selection by `valtimo.audit.contract` (default `auditlog-nl`). A
 * customer contract is any other [AuditContract] bean with its own id.
 */
@AutoConfiguration(after = [AuditActivityConfiguration::class])
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
class AuditContractConfiguration {
    @Bean
    @ConditionalOnMissingBean(AuditlogContract::class)
    fun auditlogContract(activities: ValtimoActivities): AuditlogContract = AuditlogContract(activities)

    @Bean
    @ConditionalOnMissingBean(EnglishContract::class)
    fun auditEnglishContract(activities: ValtimoActivities): EnglishContract = EnglishContract(activities)

    @Bean
    @ConditionalOnMissingBean(AuditContracts::class)
    fun auditContracts(
        contracts: List<AuditContract<*>>,
        @Value("\${${AuditContracts.PROPERTY}:${AuditlogContract.ID}}") selected: String,
    ): AuditContracts = AuditContracts(contracts, selected)
}
