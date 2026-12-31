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

package com.ritense.valtimoplugins.audit.contract

import com.ritense.valtimoplugins.audit.BaseTest
import com.ritense.valtimoplugins.audit.activity.ActivityBefore
import com.ritense.valtimoplugins.audit.contract.auditlog.AuditlogContract
import com.ritense.valtimoplugins.audit.contract.english.EnglishContract
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

class AuditContractsTest : BaseTest() {
    private val contracts = listOf(AuditlogContract(mock()), EnglishContract(mock()))

    @Test
    fun `should select the contract by id`() {
        assertThat(AuditContracts(contracts, "generic-en").active).isInstanceOf(EnglishContract::class.java)
        assertThat(AuditContracts(contracts, "auditlog-nl").active).isInstanceOf(AuditlogContract::class.java)
    }

    @Test
    fun `should fail on an unknown id and list the available ones`() {
        assertThatThrownBy { AuditContracts(contracts, "klant-x") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("klant-x")
            .hasMessageContaining("[auditlog-nl, generic-en]")
    }

    @Test
    fun `should fail when two contracts share an id`() {
        assertThatThrownBy { AuditContracts(contracts + AuditlogContract(mock()), "auditlog-nl") }
            .hasMessageContaining("auditlog-nl")
    }

    @Test
    fun `should fail at startup on a pattern of the active contract that does not parse`() {
        val broken =
            object : AuditContract<ActivityBefore> by AuditlogContract(mock()) {
                override val id = "broken"
                override val excludePatterns = listOf("FETCH /api/**")
            }

        assertThatThrownBy { AuditContracts(contracts + broken, "broken") }.hasMessageContaining("FETCH")
    }
}
