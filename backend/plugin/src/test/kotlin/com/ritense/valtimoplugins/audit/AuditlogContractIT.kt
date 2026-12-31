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

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.service.DocumentService
import com.ritense.processlink.repository.ProcessLinkRepository
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.JsonNode
import java.util.UUID

/** The default auditlog-nl contract: one test per activity, against the real Valtimo endpoints of the example case. */
class AuditlogContractIT : BaseIntegrationTest() {
    @Autowired
    lateinit var processLinkRepository: ProcessLinkRepository

    @Autowired
    lateinit var documentService: DocumentService

    lateinit var case: TestCase

    @BeforeEach
    fun setUp() {
        removeAuditConfiguration()
        case = createCase()
        configureAudit()
        clearOutbox()
    }

    @Test
    fun `should keep enumerated filters and mask free text for zaaklijst bekeken`() {
        mockMvc.perform(post("/api/v1/case/example/search?page=0&size=1000").json(mapOf("assigneeFilter" to "ALL")))

        val event = event("zaaklijst.bekeken")
        assertThat(event.text("case_definition")).isEqualTo("example")
        assertThat(event.get("pagina").asInt()).isEqualTo(1)
        assertThat(event.at("/filter/assigneeFilter").asString()).isEqualTo("ALL")
        assertThat(event.get("aantal_resultaten").asLong()).isGreaterThanOrEqualTo(1)
        assertThat(event.strings("getoonde_documenten")).contains(case.documentId)
        assertThat(event.has("enrichment")).isFalse()
        assertThat(event.has("route")).isFalse()

        clearOutbox()
        mockMvc.perform(
            post("/api/v1/case/example/search?page=1&size=10")
                .json(mapOf("assigneeFilter" to "MINE", "globalSearchFilter" to "Jan")),
        )
        val searched = event("zaaklijst.bekeken")
        assertThat(searched.get("pagina").asInt()).isEqualTo(2)
        assertThat(searched.at("/filter/globalSearchFilter").asString()).isEqualTo("***")
        assertThat(searched.toString()).doesNotContain("Jan")
    }

    @Test
    fun `should list the cases of the shown tasks for taaklijst bekeken`() {
        mockMvc.perform(post("/api/v3/task?filter=ALL&page=0&size=1000").json(emptyMap<String, Any>()))

        val event = event("taaklijst.bekeken")
        assertThat(event.at("/filter/assigneeFilter").asString()).isEqualTo("ALL")
        assertThat(event.strings("getoonde_documenten")).contains(case.documentId)
        assertThat(event.toString()).doesNotContain(case.taskId)
    }

    @Test
    fun `should point at the case for dossier geopend`() {
        mockMvc.perform(get("/api/v1/document/${case.documentId}/tab").with(user()))

        val event = event("dossier.geopend")
        assertCase(event)
        assertThat(event.has("toegewezen_aan")).isFalse()
    }

    @Test
    fun `should name the colleague for dossier geopend when assigned to someone else`() {
        // Directly: the colleague in this test has no roles, so assigning through the API is denied.
        runWithoutAuthorization { documentService.assignUserToDocument(UUID.fromString(case.documentId), COLLEAGUE_ID) }
        clearOutbox()

        mockMvc.perform(get("/api/v1/document/${case.documentId}/tab").with(user()))

        assertThat(event("dossier.geopend").text("toegewezen_aan")).isEqualTo(COLLEAGUE_USERNAME)
    }

    @Test
    fun `should record tab geopend for widget, formio and standard tabs`() {
        mockMvc.perform(get("/api/v1/document/${case.documentId}/widget-tab/summary").with(user()))
        mockMvc.perform(get("/api/v1/process-link/form-definition/gegevens?documentId=${case.documentId}").with(user()))
        mockMvc.perform(get("/api/v1/document/${case.documentId}/note").with(user()))

        val events = auditEvents().filter { it.text("action") == "tab.geopend" }
        assertThat(events.map { it.text("tab") }).containsExactly("summary", "gegevens", "notes")
        assertThat(events.map { it.text("tab_label") }).containsExactly("Summary", "Gegevens", "Notes")
        events.forEach { assertCase(it) }
    }

    @Test
    fun `should keep the document id for document geopend`() {
        val pluginConfigurationId = "0b7a9c2e-1d3f-4a5b-8c6d-7e8f9a0b1c2d"
        mockMvc.perform(
            get("/api/v1/documenten-api-preview/$pluginConfigurationId/preview/${case.documentId}/doc-1").with(user()),
        )

        val event = event("document.geopend")
        assertCase(event)
        assertThat(event.text("tab")).isEqualTo("documents")
        assertThat(event.text("document_id")).isEqualTo("doc-1")
        assertThat(event.toString()).doesNotContain(pluginConfigurationId)
    }

    @Test
    fun `should name a literal task and its form for taak geopend`() {
        mockMvc.perform(get("/api/v2/process-link/task/${case.taskId}").with(user()))

        val event = event("taak.geopend")
        assertCase(event)
        assertThat(event.text("task")).isEqualTo("Beoordelen aanvraag")
        assertThat(event.text("formulier")).isEqualTo("beoordelen-aanvraag")
        assertThat(event.toString()).doesNotContain(case.taskId)
    }

    @Test
    fun `should keep only the chosen option label and replace an expression task name by its key`() {
        val task = taskService.createTaskQuery().taskId(case.taskId).singleResult()!!
        val processLinkId =
            processLinkRepository
                .findByProcessDefinitionIdAndActivityId(task.processDefinitionId!!, "beoordelen-aanvraag")
                .single()
                .id

        mockMvc
            .perform(
                post(
                    "/api/v1/process-link/$processLinkId/form/submission?documentId=${case.documentId}&taskInstanceId=${case.taskId}",
                ).json(mapOf("pv" to mapOf("besluit" to "toekennen", "toelichting" to "vrije tekst 999990019"))),
            ).andExpect(status().is2xxSuccessful)

        val event = event("taak.afgerond")
        assertCase(event)
        assertThat(event.text("task")).isEqualTo("Beoordelen aanvraag")
        assertThat(event.text("formulier")).isEqualTo("beoordelen-aanvraag")
        assertThat(event.get("uitkomst").propertyNames()).containsExactly("Besluit")
        assertThat(event.at("/uitkomst/Besluit").asString()).isEqualTo("Toekennen")
        assertThat(event.toString()).doesNotContain("999990019").doesNotContain("Toelichting")

        clearOutbox()
        val next = taskService.createTaskQuery().processInstanceId(case.processInstanceId).singleResult()!!
        mockMvc.perform(get("/api/v2/process-link/task/${next.id}").with(user()))
        val opened = event("taak.geopend")
        assertThat(opened.text("task")).isEqualTo("controleren-besluit")
    }

    @Test
    fun `should record dossier toewijzing gewijzigd with usernames`() {
        mockMvc.perform(post("/api/v1/document/${case.documentId}/assign").json(mapOf("assigneeId" to SUBJECT)))
        val assigned = event("dossier.toewijzing.gewijzigd")
        assertCase(assigned)
        assertThat(assigned.at("/toewijzing/van").isNull).isTrue()
        assertThat(assigned.at("/toewijzing/naar").asString()).isEqualTo(USERNAME)
        assertThat(assigned.toString()).doesNotContain(SUBJECT)

        clearOutbox()
        mockMvc.perform(post("/api/v1/document/${case.documentId}/unassign").json(emptyMap<String, Any>()))
        val unassigned = event("dossier.toewijzing.gewijzigd")
        assertThat(unassigned.at("/toewijzing/van").asString()).isEqualTo(USERNAME)
        assertThat(unassigned.at("/toewijzing/naar").isNull).isTrue()
    }

    @Test
    fun `should record taak toewijzing gewijzigd to a colleague`() {
        mockMvc.perform(post("/api/v1/task/${case.taskId}/assign").json(mapOf("assignee" to COLLEAGUE_ID)))

        val event = event("taak.toewijzing.gewijzigd")
        assertCase(event)
        assertThat(event.text("task")).isEqualTo("Beoordelen aanvraag")
        assertThat(event.at("/toewijzing/van").isNull).isTrue()
        assertThat(event.at("/toewijzing/naar").asString()).isEqualTo(COLLEAGUE_USERNAME)
        assertThat(event.toString()).doesNotContain(COLLEAGUE_ID)
    }

    @Test
    fun `should record inspectie geopend, tab geopend and onderdeel bekeken`() {
        val base = "/api/management/v1/case/${case.documentId}"
        mockMvc.perform(get(base).with(user()))
        mockMvc.perform(get("$base/processes").with(user()))
        mockMvc.perform(get("$base/process-instance/${case.processInstanceId}/xml").with(user()))

        val events = auditEvents()
        assertThat(events.map { it.text("action") })
            .containsExactly("inspectie.geopend", "inspectie.tab.geopend", "inspectie.onderdeel.bekeken")
        assertThat(events.map { it.text("inspectie_tab") })
            .containsExactly("document-of-metadata", "processen", "processen")
        assertThat(events[2].at("/onderdeel/type").asString()).isEqualTo("procesinstantie")
        assertThat(events[2].at("/onderdeel/naam").asString()).isEqualTo("example-process")
        events.forEach { assertCase(it) }
    }

    @Test
    fun `should keep the level and only whether text was searched for inspectie logs gezocht`() {
        mockMvc.perform(
            post("/api/management/v1/case/${case.documentId}/logs?page=0&size=10")
                .json(mapOf("level" to "INFO", "likeFormattedMessage" to "Jan Jansen")),
        )

        val event = event("inspectie.logs.gezocht")
        assertCase(event)
        assertThat(event.at("/log_filter/niveau").asString()).isEqualTo("INFO")
        assertThat(event.at("/log_filter/bericht_bevat").asBoolean()).isTrue()
        assertThat(event.toString()).doesNotContain("Jan Jansen")
    }

    @Test
    fun `should list changed paths and versions but never values for inspectie document gewijzigd`() {
        mockMvc
            .perform(
                put("/api/management/v1/case/${case.documentId}").json(
                    mapOf(
                        "documentId" to case.documentId,
                        "content" to mapOf("name" to "Piet Pietersen", "status" to "nieuw"),
                    ),
                ),
            ).andExpect(status().is2xxSuccessful)

        val event = event("inspectie.document.gewijzigd")
        assertCase(event)
        assertThat(event.strings("gewijzigde_paden")).containsExactly("/name")
        val versionBefore = event.at("/versie/van").asLong()
        assertThat(event.at("/versie/naar").asLong()).isGreaterThan(versionBefore)
        assertThat(event.toString()).doesNotContain("Piet").doesNotContain("Jan")
    }

    @Test
    fun `should keep only the name for inspectie variabele toegevoegd, gewijzigd and verwijderd`() {
        val instance = "/api/management/v1/case/${case.documentId}/process-instance/${case.processInstanceId}"
        val variables = "$instance/variables"
        mockMvc
            .perform(post(variables).json(mapOf("name" to "extra", "type" to "STRING", "value" to "geheim 999990019")))
            .andExpect(status().is2xxSuccessful)
        mockMvc
            .perform(
                put("$variables/extra").json(mapOf("name" to "extra", "type" to "STRING", "value" to "nog geheimer")),
            ).andExpect(status().is2xxSuccessful)
        mockMvc.perform(delete("$variables/extra").with(user())).andExpect(status().is2xxSuccessful)

        val events = auditEvents()
        assertThat(events.map { it.text("action") }).containsExactly(
            "inspectie.variabele.toegevoegd",
            "inspectie.variabele.gewijzigd",
            "inspectie.variabele.verwijderd",
        )
        assertThat(events.map { it.text("variabele") }).containsOnly("extra")
        assertThat(events.toString()).doesNotContain("geheim")
    }

    @Test
    fun `should record inspection without the admin role as denied`() {
        mockMvc.perform(get("/api/management/v1/case/${case.documentId}").with(user("ROLE_USER")))

        val event = auditEvents().single()
        assertThat(event.text("result")).isEqualTo("denied")
        assertThat(event.text("action")).startsWith("inspectie.")
        assertCase(event)
    }

    @Test
    fun `should keep only property keys for applicatielog gezocht`() {
        mockMvc.perform(
            post("/api/management/v1/logging?page=0&size=10").json(
                mapOf(
                    "level" to "ERROR",
                    "likeFormattedMessage" to "zoektekst",
                    "properties" to listOf(mapOf("key" to "bsn", "value" to "999990019")),
                ),
            ),
        )

        val event = event("applicatielog.gezocht")
        assertThat(event.at("/log_filter/niveau").asString()).isEqualTo("ERROR")
        assertThat(event.at("/log_filter/bericht_bevat").asBoolean()).isTrue()
        assertThat(event.strings("/log_filter/eigenschappen")).containsExactly("bsn")
        assertThat(event.toString()).doesNotContain("999990019").doesNotContain("zoektekst")
    }

    @Test
    fun `should record notitie toegevoegd without its text`() {
        mockMvc.perform(post("/api/v1/document/${case.documentId}/note").json(mapOf("content" to "geheime notitie")))

        val event = event("notitie.toegevoegd")
        assertCase(event)
        assertThat(event.text("tab")).isEqualTo("notes")
        assertThat(event.toString()).doesNotContain("geheime")
    }

    private fun MockHttpServletRequestBuilder.json(body: Any): MockHttpServletRequestBuilder =
        with(user())
            .contentType(MediaType.APPLICATION_JSON)
            .content(objectMapper.writeValueAsString(body))

    private fun event(action: String): JsonNode {
        val events = auditEvents()
        val matching = events.filter { it.text("action") == action }
        assertThat(matching).describedAs("events: %s", events).hasSize(1)
        return matching.single()
    }

    private fun assertCase(event: JsonNode) {
        assertThat(event.at("/object/type").asString()).isEqualTo("zaak")
        assertThat(event.at("/object/id").asString()).isEqualTo(case.documentId)
        assertThat(event.at("/object/case_definition").asString()).isEqualTo("example")
    }

    private fun JsonNode.text(field: String): String? = get(field)?.takeIf { it.isString }?.stringValue()

    private fun JsonNode.strings(pointer: String): List<String> =
        (if (pointer.startsWith("/")) at(pointer) else path(pointer)).values().map { it.asString() }
}
