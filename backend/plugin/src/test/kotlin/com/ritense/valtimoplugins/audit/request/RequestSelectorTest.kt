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

package com.ritense.valtimoplugins.audit.request

import com.ritense.valtimoplugins.audit.BaseTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class RequestSelectorTest : BaseTest() {
    private val selector =
        RequestSelector(
            listOf("/api/**"),
            listOf("/api/v1/ping", "/api/v1/sse/**", "POST /api/v1/permissions", "/api/operaton-rest/**"),
        )

    @Test
    fun `should include api paths and honour excludes`() {
        assertThat(selector.isSelected("GET", "/api/v1/document/1")).isTrue()
        assertThat(selector.isSelected("GET", "/api/v1/ping")).isFalse()
        assertThat(selector.isSelected("GET", "/api/v1/sse/subscribe")).isFalse()
        assertThat(selector.isSelected("GET", "/api/operaton-rest/engine/default/task")).isFalse()
        assertThat(selector.isSelected("GET", "/management/health")).isFalse()
    }

    @Test
    fun `should exclude only the method of a method prefix`() {
        assertThat(selector.isSelected("POST", "/api/v1/permissions")).isFalse()
        assertThat(selector.isSelected("post", "/api/v1/permissions")).isFalse()
        assertThat(selector.isSelected("GET", "/api/v1/permissions")).isTrue()
    }

    @Test
    fun `should reject invalid patterns`() {
        assertThrows<IllegalArgumentException> { RequestSelector.parse("FETCH /api/**") }
        assertThrows<IllegalArgumentException> { RequestSelector.parse("api/**") }
        assertThrows<IllegalArgumentException> { RequestSelector.parse("/api/{unclosed") }
        assertThrows<IllegalArgumentException> { RequestSelector.parse("  ") }
    }
}
