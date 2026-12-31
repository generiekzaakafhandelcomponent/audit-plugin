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

class CaseListFilterTest : BaseTest() {
    private val mapper = JsonMapper()

    @Test
    fun `should keep enumerated filters and mask free text`() {
        val body =
            mapper.readTree(
                """
                {"assigneeFilter": "MINE", "searchOperator": "AND", "statusFilter": ["open", null],
                 "globalSearchFilter": "999990019",
                 "otherFilters": [{"key": "soort", "values": ["a"]}, {"key": "naam", "values": ["Jan"]}]}
                """.trimIndent(),
            )

        val filter = CaseActivities.filter(body, setOf("soort"))

        assertThat(filter).containsExactlyEntriesOf(
            mapOf(
                "assigneeFilter" to "MINE",
                "searchOperator" to "AND",
                "statusFilter" to listOf("open", null),
                "globalSearchFilter" to "***",
                "soort" to listOf("a"),
                "naam" to "***",
            ),
        )
    }
}
