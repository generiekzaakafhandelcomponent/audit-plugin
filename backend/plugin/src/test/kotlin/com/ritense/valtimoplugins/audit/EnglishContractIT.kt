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

import com.ritense.valtimoplugins.audit.TestApplication.Companion.BASE
import com.ritense.valtimoplugins.audit.contract.AuditContracts
import com.ritense.valtimoplugins.audit.contract.english.EnglishContract
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.JsonNode

/** The same requests as [AuditlogContractIT], under `valtimo.audit.contract=generic-en`. */
@TestPropertySource(properties = ["valtimo.audit.contract=generic-en"])
class EnglishContractIT : BaseIntegrationTest() {
    @Autowired
    lateinit var contracts: AuditContracts

    lateinit var case: TestCase

    @BeforeEach
    fun setUp() {
        removeAuditConfiguration()
        case = createCase()
        configureAudit()
        clearOutbox()
    }

    @Test
    fun `should select the English contract`() {
        assertThat(contracts.active).isInstanceOf(EnglishContract::class.java)
    }

    @Test
    fun `should write English field names for case opened`() {
        mockMvc.perform(get("/api/v1/document/${case.documentId}/tab").with(user()))

        val event = singleEvent()
        assertThat(event.text("action")).isEqualTo("case.opened")
        assertThat(event.text("source")).isEqualTo("valtimo")
        assertThat(event.get("status").asInt()).isEqualTo(200)
        assertThat(event.at("/object/type").asString()).isEqualTo("case")
        assertThat(event.at("/object/id").asString()).isEqualTo(case.documentId)
        assertThat(event.text("route")).isEqualTo("GET /api/v1/document/{documentId}/tab")
        assertThat(event.has("toegewezen_aan")).isFalse()
    }

    @Test
    fun `should send a client error with its status`() {
        mockMvc.perform(get("$BASE/missing/42").with(user())).andExpect(status().isNotFound)

        val event = singleEvent()
        assertThat(event.text("result")).isEqualTo("client_error")
        assertThat(event.get("status").asInt()).isEqualTo(404)
        assertThat(event.text("reason")).isEqualTo("NOT_FOUND")
    }

    @Test
    fun `should write the assignment from and to by username`() {
        mockMvc.perform(
            post("/api/v1/task/${case.taskId}/assign")
                .with(user())
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(mapOf("assignee" to COLLEAGUE_ID))),
        )

        val event = singleEvent()
        assertThat(event.text("action")).isEqualTo("task.assignment.changed")
        assertThat(event.text("task")).isEqualTo("Beoordelen aanvraag")
        assertThat(event.at("/assignment/from").isNull).isTrue()
        assertThat(event.at("/assignment/to").asString()).isEqualTo(COLLEAGUE_USERNAME)
        assertThat(event.toString()).doesNotContain(COLLEAGUE_ID)
    }

    private fun JsonNode.text(field: String): String? = get(field)?.takeIf { it.isString }?.stringValue()
}
