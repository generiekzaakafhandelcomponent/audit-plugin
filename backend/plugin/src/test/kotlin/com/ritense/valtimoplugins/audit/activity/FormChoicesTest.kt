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

class FormChoicesTest : BaseTest() {
    private val mapper = JsonMapper()
    private val formChoices = FormChoices(mapper)
    private val form =
        """
        {"components": [
          {"type": "radio", "key": "pv.besluit", "label": "Genomen besluit", "values": [{"label": "Toekennen", "value": "toekennen"}, {"label": "Afwijzen", "value": "afwijzen"}]},
          {"type": "textarea", "key": "pv.toelichting", "label": "Toelichting"},
          {"type": "select", "key": "soort", "label": "Bijstandsvorm", "data": {"values": [{"label": "Uitkering om niet", "value": "a"}]}},
          {"type": "selectboxes", "key": "opties", "label": "Opties", "values": [{"label": "X", "value": "x"}, {"label": "Y", "value": "y"}, {"label": "Z", "value": "z"}]},
          {"type": "checkbox", "key": "akkoord", "label": "Akkoord"},
          {"type": "panel", "components": [{"type": "radio", "key": "genest", "values": [{"label": "Eén", "value": "1"}]}]},
          {"type": "radio", "key": "dubbel", "label": "Akkoord", "values": [{"value": "ja"}]}
        ]}
        """.trimIndent()

    @Test
    fun `should take only chosen options by label, never free text`() {
        val submission =
            mapper.readTree(
                """
                {"pv": {"besluit": "toekennen", "toelichting": "vrije tekst"}, "soort": "a",
                 "opties": {"z": true, "x": true, "y": false}, "akkoord": false, "genest": "1", "dubbel": "ja"}
                """.trimIndent(),
            )

        val outcome = formChoices.outcome(form, submission)

        assertThat(outcome).containsExactlyEntriesOf(
            linkedMapOf(
                "Genomen besluit" to "Toekennen",
                "Bijstandsvorm" to "Uitkering om niet",
                "Opties" to "X, Z",
                "Akkoord" to false,
                "genest" to "Eén",
                "dubbel" to "ja",
            ),
        )
    }

    @Test
    fun `should leave out values outside the options`() {
        val outcome =
            formChoices.outcome(
                form,
                mapper.readTree("""{"data": {"pv.besluit": "999990019", "soort": "b", "opties": {"x": false}}}"""),
            )

        assertThat(outcome).isEmpty()
    }
}
