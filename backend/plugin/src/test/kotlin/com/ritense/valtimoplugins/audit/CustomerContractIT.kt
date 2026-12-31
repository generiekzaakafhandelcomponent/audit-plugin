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

import io.micrometer.core.instrument.MeterRegistry
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.context.TestPropertySource
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.JsonNode

/**
 * A customer contract defined outside the plugin ([TestCustomerContract]): the Dutch events plus a
 * looked-up field, a before/after pair written before and after the request, and no event for one route.
 */
@TestPropertySource(properties = ["valtimo.audit.contract=${TestCustomerContract.ID}"])
class CustomerContractIT : BaseIntegrationTest() {
    @Autowired
    lateinit var zaakNummer: TestZaakNummer

    @Autowired
    lateinit var meterRegistry: MeterRegistry

    lateinit var case: TestCase

    @BeforeEach
    fun setUp() {
        removeAuditConfiguration()
        case = createCase()
        configureAudit()
        clearOutbox()
        zaakNummer.calls.set(0)
    }

    @AfterEach
    fun tearDown() {
        zaakNummer.fail.set(false)
    }

    @Test
    fun `should add the zaak nummer to the Dutch event, once per event`() {
        mockMvc.perform(get("/api/v1/document/${case.documentId}/tab").with(user()))

        val event = singleEvent()
        assertThat(event.text("action")).isEqualTo("dossier.geopend")
        assertThat(event.at("/object/type").asString()).isEqualTo("zaak")
        assertThat(event.text("zaak_nummer")).isEqualTo("ZAAK-" + case.documentId.take(8))
        assertThat(zaakNummer.calls.get()).isEqualTo(1)
    }

    @Test
    fun `should not look up the zaak nummer for an event without a case`() {
        mockMvc.perform(post("/api/v1/case/example/search?page=0&size=10").json(mapOf("assigneeFilter" to "ALL")))

        assertThat(singleEvent().has("zaak_nummer")).isFalse()
        assertThat(zaakNummer.calls.get()).isZero()
    }

    @Test
    fun `should report the assignee before and after the request`() {
        mockMvc.perform(post("/api/v1/document/${case.documentId}/assign").json(mapOf("assigneeId" to SUBJECT)))

        val assigned = singleEvent()
        assertThat(assigned.text("action")).isEqualTo("dossier.toewijzing.gewijzigd")
        assertThat(assigned.at("/behandelaar/voor").isNull).isTrue()
        assertThat(assigned.at("/behandelaar/na").asString()).isEqualTo(USERNAME)

        clearOutbox()
        mockMvc.perform(post("/api/v1/document/${case.documentId}/unassign").json(emptyMap<String, Any>()))

        val unassigned = singleEvent()
        assertThat(unassigned.at("/behandelaar/voor").asString()).isEqualTo(USERNAME)
        assertThat(unassigned.at("/behandelaar/na").isNull).isTrue()
    }

    @Test
    fun `should send no event for a path the contract excludes`() {
        mockMvc.perform(get("${TestApplication.BASE}/excluded").with(user())).andExpect(status().isOk)

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should send no event for a route the contract skips`() {
        mockMvc.perform(post("/api/management/v1/logging?page=0&size=10").json(mapOf("level" to "ERROR")))

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should send the event marked partial when the lookup fails`() {
        zaakNummer.fail.set(true)
        val failures = failureCount()

        mockMvc.perform(get("/api/v1/document/${case.documentId}/tab").with(user()))

        val event = singleEvent()
        assertThat(event.text("action")).isEqualTo("dossier.geopend")
        assertThat(event.has("zaak_nummer")).isFalse()
        assertThat(event.text("enrichment")).isEqualTo("partial")
        assertThat(failureCount()).isEqualTo(failures + 1)
    }

    private fun failureCount(): Double =
        meterRegistry
            .find("valtimo.audit.events.enrichment.failures")
            .tag("enricher", "zaak-nummer")
            .counter()
            ?.count() ?: 0.0

    private fun MockHttpServletRequestBuilder.json(body: Any): MockHttpServletRequestBuilder =
        with(user())
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body))

    private fun JsonNode.text(field: String): String? = get(field)?.takeIf { it.isString }?.stringValue()
}
