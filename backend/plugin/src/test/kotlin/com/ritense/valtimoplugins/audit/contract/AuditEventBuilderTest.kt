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
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class AuditEventBuilderTest : BaseTest() {
    private val builder = AuditEventBuilder()

    @Test
    fun `should let later values override earlier ones and null remove a field`() {
        builder["action"] = "api.geraadpleegd"
        builder["status"] = 200
        builder["action"] = "dossier.geopend"
        builder["status"] = null

        val event = builder.build()
        assertThat(event.get("action").stringValue()).isEqualTo("dossier.geopend")
        assertThat(event.has("status")).isFalse()
    }

    @Test
    fun `should turn maps and lists into JSON`() {
        builder.field("filter", mapOf("assigneeFilter" to "MINE")).field("ids", listOf("a", "b"))

        val event = builder.build()
        assertThat(event.at("/filter/assigneeFilter").stringValue()).isEqualTo("MINE")
        assertThat(event.get("ids").values().map { it.stringValue() }).containsExactly("a", "b")
    }

    @Test
    fun `should remove a field by its literal name, also with a dot in it`() {
        builder.field("a.b", "literal").field("a", mapOf("b" to "nested")).field("label", "x")

        builder.remove("a.b")
        builder.remove("label")
        builder.remove("unknown")

        val event = builder.build()
        assertThat(event.has("a.b")).isFalse()
        assertThat(event.at("/a/b").stringValue()).isEqualTo("nested")
        assertThat(event.has("label")).isFalse()
    }

    @Test
    fun `should remove a nested field by its path`() {
        builder
            .field(
                "client",
                mapOf("ip" to "10.0.0.1", "user_agent" to "agent"),
            ).field("client.user_agent", "literal")

        builder.removeNested("client", "user_agent")
        builder.removeNested("unknown", "field")

        val event = builder.build()
        assertThat(event.get("client").propertyNames()).containsExactly("ip")
        assertThat(event.get("client.user_agent").stringValue()).isEqualTo("literal")
    }

    @Test
    fun `should return a copy from build`() {
        builder["a"] = 1
        val first = builder.build()
        builder["a"] = 2

        assertThat(first.get("a").asInt()).isEqualTo(1)
        assertThat(builder.build().get("a").asInt()).isEqualTo(2)
    }

    @Test
    fun `should read a string field as text and anything else as null`() {
        builder.field("action", "x").field("count", 1)

        assertThat(builder.text("action")).isEqualTo("x")
        assertThat(builder.text("count")).isNull()
        assertThat(builder.text("missing")).isNull()
    }

    @Test
    fun `should take scalars by their JSON form`() {
        builder["enum"] = Thread.State.RUNNABLE
        builder["uuid"] = UUID.fromString("00000000-0000-0000-0000-000000000001")
        builder["instant"] = Instant.parse("2026-01-01T00:00:00Z")
        builder["nested"] = mapOf("list" to listOf(1, null, mapOf(2 to true)))

        val event = builder.build()
        assertThat(event.get("enum").stringValue()).isEqualTo("RUNNABLE")
        assertThat(event.get("uuid").stringValue()).isEqualTo("00000000-0000-0000-0000-000000000001")
        assertThat(event.get("instant").stringValue()).isEqualTo("2026-01-01T00:00:00Z")
        assertThat(event.at("/nested/list/1").isNull).isTrue()
        assertThat(event.at("/nested/list/2/2").booleanValue()).isTrue()
    }

    @Test
    fun `should refuse an object that is not a JSON value`() {
        data class CaseInfo(
            val id: String,
        )

        assertThatThrownBy { builder["case"] = CaseInfo("1") }
            .isInstanceOf(IllegalArgumentException::class.java)
            .hasMessageContaining("CaseInfo")
        assertThat(builder.has("case")).isFalse()
    }
}
