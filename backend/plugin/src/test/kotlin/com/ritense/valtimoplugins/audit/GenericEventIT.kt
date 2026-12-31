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
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.slf4j.MDC
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.request
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status

class GenericEventIT : BaseIntegrationTest() {
    @BeforeEach
    fun setUp() {
        configureAudit()
        clearOutbox()
    }

    @Test
    fun `should write one event for a successful request`() {
        mockMvc
            .perform(
                get("$BASE/document/{documentId}", "42")
                    .with(user())
                    .header("User-Agent", "test-agent")
                    .header("traceparent", TRACEPARENT),
            ).andExpect(status().isOk)

        val cloudEvent = auditCloudEvents().single()
        assertThat(cloudEvent.get("type").asString()).isEqualTo(AuditEnvelope.TYPE)
        val data = cloudEvent.get("data")
        // Authentication name: the token subject in this test, the email under Valtimo's Keycloak authenticator.
        assertThat(data.get("userId").asString()).isEqualTo(SUBJECT)
        assertThat(data.get("roles").values().map { it.asString() })
            .containsExactlyInAnyOrder("ROLE_USER", "ROLE_ADMIN")
        assertThat(data.get("resultId").asString()).isNotBlank()
        val result = data.get("result")
        assertThat(result.get("source").asString()).isEqualTo("gzac")
        assertThat(result.get("action").asString()).isEqualTo("api.geraadpleegd")
        assertThat(result.get("result").asString()).isEqualTo("success")
        assertThat(result.get("route").asString()).isEqualTo("GET $BASE/document/{documentId}")
        assertThat(result.at("/path_variables/documentId").asString()).isEqualTo("42")
        assertThat(result.at("/label/nl").asString()).isEqualTo("Testdocument ophalen")
        assertThat(result.at("/client/ip").asString()).isEqualTo("127.0.0.1")
        assertThat(result.at("/client/user_agent").asString()).isEqualTo("test-agent")
        assertThat(result.get("trace_id").asString()).isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736")
        assertThat(result.propertyNames()).containsExactlyInAnyOrder(
            "time",
            "source",
            "action",
            "result",
            "route",
            "path_variables",
            "label",
            "client",
            "trace_id",
        )
        assertThat(result.toString()).doesNotContain(USERNAME).doesNotContain(SUBJECT)
    }

    @Test
    fun `should prefer the server-side trace id over the traceparent header`() {
        MDC.put("traceId", "0af7651916cd43dd8448eb211c80319c")
        try {
            mockMvc
                .perform(get("$BASE/document/{documentId}", "42").with(user()).header("traceparent", TRACEPARENT))
                .andExpect(status().isOk)
        } finally {
            MDC.remove("traceId")
        }

        assertThat(singleEvent().get("trace_id").asString()).isEqualTo("0af7651916cd43dd8448eb211c80319c")
    }

    @Test
    fun `should take the trace id from the request thread, also when an async request completes on another`() {
        val started =
            try {
                MDC.put("traceId", "0af7651916cd43dd8448eb211c80319c")
                mockMvc
                    .perform(get("$BASE/async").with(user()))
                    .andExpect(request().asyncStarted())
                    .andReturn()
            } finally {
                MDC.remove("traceId")
            }

        mockMvc.perform(asyncDispatch(started)).andExpect(status().isOk)

        assertThat(singleEvent().get("trace_id").asString()).isEqualTo("0af7651916cd43dd8448eb211c80319c")
    }

    @Test
    fun `should leave out path variables outside the allowlist and query parameters`() {
        mockMvc
            .perform(get("$BASE/document/{documentId}/owner/{email}?name=jan", "42", "jan@example.com").with(user()))
            .andExpect(status().isOk)

        val event = singleEvent()
        assertThat(event.toString()).doesNotContain("jan@example.com").doesNotContain("name=jan")
        assertThat(event.get("path_variables").propertyNames()).containsExactly("documentId")
    }

    @Test
    fun `should write one denied event with resolved route on a url level denial`() {
        mockMvc.perform(get("$BASE/admin/{documentId}", "42").with(user("ROLE_USER"))).andExpect(status().isForbidden)

        val event = singleEvent()
        assertThat(event.get("route").asString()).isEqualTo("GET $BASE/admin/{documentId}")
        assertThat(event.at("/path_variables/documentId").asString()).isEqualTo("42")
        assertThat(event.get("result").asString()).isEqualTo("denied")
        assertThat(event.get("reden").asString()).isEqualTo("FORBIDDEN")
    }

    @Test
    fun `should write one denied event when the handler throws a denial`() {
        mockMvc.perform(get("$BASE/denied/{documentId}", "42").with(user())).andExpect(status().isForbidden)

        val event = singleEvent()
        assertThat(event.get("route").asString()).isEqualTo("GET $BASE/denied/{documentId}")
        assertThat(event.get("result").asString()).isEqualTo("denied")
        assertThat(event.get("reden").asString()).isEqualTo("FORBIDDEN")
        assertThat(event.has("detail")).isFalse()
    }

    @Test
    fun `should write no event for a client error other than 401 and 403`() {
        mockMvc.perform(get("$BASE/missing/{documentId}", "42").with(user())).andExpect(status().isNotFound)

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should write one error event with the exception message on a server error`() {
        mockMvc.perform(get("$BASE/failing").with(user())).andExpect(status().isInternalServerError)

        val event = singleEvent()
        assertThat(event.get("result").asString()).isEqualTo("error")
        assertThat(event.get("detail").asString()).isEqualTo("personal data 999990019 in message")
    }

    @Test
    fun `should write no event for routes the contract excludes`() {
        mockMvc.perform(get("/api/v1/ping").with(user()))

        assertThat(auditEvents()).isEmpty()
    }

    @Test
    fun `should write no event for an anonymous request`() {
        mockMvc.perform(get("$BASE/document/{documentId}", "42")).andExpect(status().is4xxClientError)

        assertThat(auditEvents()).isEmpty()
    }
}
