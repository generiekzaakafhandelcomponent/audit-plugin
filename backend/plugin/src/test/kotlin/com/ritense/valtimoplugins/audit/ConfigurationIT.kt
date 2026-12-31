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
import com.ritense.valtimoplugins.audit.plugin.AuditPlugin
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import tools.jackson.databind.JsonNode

class ConfigurationIT : BaseIntegrationTest() {
    @BeforeEach
    fun setUp() {
        removeAuditConfiguration()
        clearOutbox()
    }

    @AfterEach
    fun tearDown() = removeAuditConfiguration()

    @Test
    fun `should write no event without a configuration`() {
        mockMvc.perform(get("$BASE/document/{documentId}", "42").with(user())).andExpect(status().isOk)

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should write no event for an inactive configuration`() {
        configureAudit(active = false)

        mockMvc.perform(get("$BASE/document/{documentId}", "42").with(user())).andExpect(status().isOk)

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should reload configuration changes through the API after commit`() {
        val id = createThroughApi()
        assertThat(configurationCache.isActive()).isTrue()

        mockMvc.perform(get("$BASE/document/{documentId}", "1").with(user())).andExpect(status().isOk)
        assertThat(testEvents()).hasSize(1)

        updateThroughApi(id, active = false)
        assertThat(configurationCache.isActive()).isFalse()
        mockMvc.perform(get("$BASE/document/{documentId}", "2").with(user())).andExpect(status().isOk)
        assertThat(testEvents()).hasSize(1)

        updateThroughApi(id, active = true)
        assertThat(configurationCache.isActive()).isTrue()
        mockMvc.perform(get("$BASE/document/{documentId}", "3").with(user())).andExpect(status().isOk)
        assertThat(testEvents()).hasSize(2)

        mockMvc
            .perform(
                delete("/api/v1/plugin/configuration/{id}", id).with(user()),
            ).andExpect(status().is2xxSuccessful)
        assertThat(configurationCache.isActive()).isFalse()
    }

    @Test
    fun `should allow only one configuration`() {
        createThroughApi()

        mockMvc
            .perform(
                post("/api/v1/plugin/configuration")
                    .with(user())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(createBody(active = true)),
            ).andExpect { assertThat(it.response.status).isGreaterThanOrEqualTo(400) }

        assertThat(pluginService.findPluginConfigurations(AuditPlugin::class.java)).hasSize(1)
    }

    private fun testEvents(): List<JsonNode> =
        auditEvents().filter { it.get("route")?.asString()?.startsWith("GET $BASE") == true }

    private fun createThroughApi(): String {
        val response =
            mockMvc
                .perform(
                    post("/api/v1/plugin/configuration")
                        .with(user())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createBody(active = true)),
                ).andExpect(status().is2xxSuccessful)
                .andReturn()
                .response.contentAsString
        return objectMapper.readTree(response).get("id").asString()
    }

    private fun updateThroughApi(
        id: String,
        active: Boolean,
    ) {
        mockMvc
            .perform(
                put("/api/v1/plugin/configuration/{id}", id)
                    .with(user())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(
                        objectMapper.writeValueAsString(
                            mapOf(
                                "title" to "Audit",
                                "properties" to mapOf("active" to active),
                            ),
                        ),
                    ),
            ).andExpect(status().is2xxSuccessful)
    }

    private fun createBody(active: Boolean): String =
        objectMapper.writeValueAsString(
            mapOf(
                "title" to "Audit",
                "definitionKey" to AuditPlugin.PLUGIN_KEY,
                "properties" to mapOf("active" to active),
            ),
        )
}
