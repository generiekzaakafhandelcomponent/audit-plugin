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

package com.ritense.valtimoplugins.audit.contract.auditlog

import com.ritense.valtimoplugins.audit.BaseTest
import com.ritense.valtimoplugins.audit.activity.CaseOpened
import com.ritense.valtimoplugins.audit.activity.InspectionPart
import com.ritense.valtimoplugins.audit.activity.InspectionPartViewed
import com.ritense.valtimoplugins.audit.activity.InspectionTab
import com.ritense.valtimoplugins.audit.activity.TaskCompleted
import com.ritense.valtimoplugins.audit.activity.TaskInfo
import com.ritense.valtimoplugins.audit.activity.TaskOpened
import com.ritense.valtimoplugins.audit.contract.ContractRendering.facts
import com.ritense.valtimoplugins.audit.contract.ContractRendering.render
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.domain.TaskRef
import com.ritense.valtimoplugins.audit.request.Outcome
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock

class AuditlogContractTest : BaseTest() {
    private val contract = AuditlogContract(mock())
    private val case = CaseRef("doc-1", "example", "1.0.0", "collega", 3)

    @Test
    fun `should send no event for a client error, unless an activity turns it into a success`() {
        assertThat(render(contract, facts(status = 404))).isNull()

        val task = TaskRef("t-1", "Beoordelen", "beoordelen", null, "p-1", "pd-1", "doc-1")
        val opened =
            render(
                contract,
                facts(TaskOpened(case, TaskInfo(task, "Beoordelen", null), Outcome.SUCCESS), status = 404),
            )!!
        assertThat(opened.get("result").stringValue()).isEqualTo("success")
        assertThat(opened.get("action").stringValue()).isEqualTo("taak.geopend")
    }

    @Test
    fun `should point object at the zaak and leave unknown parts out of a stub`() {
        val known = render(contract, facts(CaseOpened(case)))!!
        assertThat(known.at("/object/type").stringValue()).isEqualTo("zaak")
        assertThat(known.at("/object/case_definition").stringValue()).isEqualTo("example")
        assertThat(known.get("toegewezen_aan").stringValue()).isEqualTo("collega")

        val stub = render(contract, facts(CaseOpened(CaseRef.stub("doc-2"))))!!
        assertThat(stub.get("object").propertyNames()).containsExactly("type", "id")
        assertThat(stub.has("toegewezen_aan")).isFalse()
    }

    @Test
    fun `should drop the request fields once an activity names the action, and mark partial`() {
        val generic = render(contract, facts())!!
        assertThat(generic.get("action").stringValue()).isEqualTo("api.geraadpleegd")
        assertThat(generic.has("route")).isTrue()

        val event = render(contract, facts(CaseOpened(case)), partial = true)!!
        assertThat(event.has("route")).isFalse()
        assertThat(event.has("label")).isFalse()
        assertThat(event.get("enrichment").stringValue()).isEqualTo("partial")
    }

    @Test
    fun `should word checkbox choices as Ja or Nee`() {
        val event =
            render(
                contract,
                facts(TaskCompleted(case, null, mapOf("Akkoord" to true, "Besluit" to "Toekennen"))),
            )!!

        assertThat(event.at("/uitkomst/Akkoord").stringValue()).isEqualTo("Ja")
        assertThat(event.at("/uitkomst/Besluit").stringValue()).isEqualTo("Toekennen")
    }

    @Test
    fun `should name inspection tabs and parts in Dutch`() {
        val viewed =
            InspectionPartViewed(case, InspectionTab.BUILDING_BLOCKS, InspectionPart.BuildingBlock("bb-1", null))
        val event = render(contract, facts(viewed))!!

        assertThat(event.get("inspectie_tab").stringValue()).isEqualTo("bouwblokken")
        assertThat(event.get("onderdeel").propertyNames()).containsExactly("type", "id")
        assertThat(event.at("/onderdeel/type").stringValue()).isEqualTo("bouwblok")
    }
}
