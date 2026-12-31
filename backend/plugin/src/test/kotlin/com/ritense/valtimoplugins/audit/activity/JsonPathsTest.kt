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

package com.ritense.valtimoplugins.audit.activity

import com.ritense.valtimoplugins.audit.BaseTest
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import tools.jackson.databind.json.JsonMapper

class JsonPathsTest : BaseTest() {
    private val mapper = JsonMapper()

    @Test
    fun `should list changed, added and removed leaves as JSON pointers`() {
        val before = mapper.readTree("""{"name": "Jan", "a/b": 1, "list": [1, 2], "same": true, "gone": "x"}""")
        val after = mapper.readTree("""{"name": "Piet", "a/b": 2, "list": [1, 3, 4], "same": true, "new": "y"}""")

        assertThat(JsonPaths.changed(before, after))
            .containsExactlyInAnyOrder("/name", "/a~1b", "/list/1", "/list/2", "/gone", "/new")
    }

    @Test
    fun `should give no paths without changes`() {
        val node = mapper.readTree("""{"a": {"b": [1]}}""")

        assertThat(JsonPaths.changed(node, node.deepCopy())).isEmpty()
    }
}
