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

package com.ritense.valtimoplugins.audit

import com.ritense.outbox.LocalOutboxService
import com.ritense.outbox.OutboxService
import com.ritense.valtimoplugins.audit.TestApplication.Companion.BASE
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.annotation.Import
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

/** Outbox disabled: Valtimo's local outbox publishes the event in-process only; nothing is stored. */
@TestPropertySource(properties = ["valtimo.outbox.enabled=false"])
@Import(CapturedCloudEvents::class)
class OutboxDisabledIT : BaseIntegrationTest() {
    @Autowired
    lateinit var captured: CapturedCloudEvents

    @Autowired
    lateinit var outboxService: OutboxService

    @BeforeEach
    fun setUp() {
        configureAudit()
        captured.events.clear()
    }

    @Test
    fun `should publish the event in-process without storing it`() {
        mockMvc.perform(get("$BASE/document/{documentId}", "42").with(user())).andExpect(status().isOk)

        val event = captured.events.single { it.type == AuditEnvelope.TYPE }
        val data = objectMapper.readTree(event.data!!.toBytes())
        assertThat(data.at("/result/route").asString()).isEqualTo("GET $BASE/document/{documentId}")
        assertThat(data.at("/result/result").asString()).isEqualTo("success")
        assertThat(outboxService).isInstanceOf(LocalOutboxService::class.java)
        assertThat(outboxMessages.ifAvailable).isNull()
    }
}
