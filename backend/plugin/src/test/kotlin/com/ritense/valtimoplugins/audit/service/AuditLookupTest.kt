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

package com.ritense.valtimoplugins.audit.service

import com.ritense.valtimo.contract.blueprint.BlueprintType
import com.ritense.valtimoplugins.audit.BaseTest
import com.ritense.valtimoplugins.audit.domain.CaseRef
import com.ritense.valtimoplugins.audit.repository.AuditDocumentRepository
import com.ritense.valtimoplugins.audit.repository.CaseRow
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify
import org.mockito.kotlin.verifyNoMoreInteractions
import org.mockito.kotlin.whenever
import org.semver4j.Semver
import java.util.UUID

class AuditLookupTest : BaseTest() {
    private val documentRepository = mock<AuditDocumentRepository>()
    private val lookup = AuditLookup(documentRepository, mock(), mock(), mock(), mock(), mock(), mock())

    @Test
    fun `should resolve a building-block document to its case`() {
        val blockId = UUID.randomUUID()
        val caseId = UUID.randomUUID()
        whenever(documentRepository.findCase(blockId)).thenReturn(
            row(blockId, BlueprintType.BUILDING_BLOCK, "aanvrager", caseDocumentId = caseId),
        )

        val case = lookup.case(blockId.toString())

        assertThat(case).isEqualTo(
            CaseRef(caseId.toString(), "example", "1.0.0", "auditor", 3, blockId.toString(), "aanvrager"),
        )
    }

    @Test
    fun `should keep a building-block document without a case as its own case`() {
        val blockId = UUID.randomUUID()
        whenever(documentRepository.findCase(blockId))
            .thenReturn(row(blockId, BlueprintType.BUILDING_BLOCK, "aanvrager"))

        val case = lookup.case(blockId.toString())

        assertThat(case?.documentId).isEqualTo(blockId.toString())
        assertThat(case?.buildingBlockDocumentId).isEqualTo(blockId.toString())
        assertThat(case?.buildingBlockKey).isEqualTo("aanvrager")
    }

    @Test
    fun `should treat a case document as its own case and a non-uuid as unknown`() {
        val caseId = UUID.randomUUID()
        whenever(documentRepository.findCase(caseId)).thenReturn(row(caseId, BlueprintType.CASE, "example"))

        assertThat(lookup.case(caseId.toString())?.buildingBlockDocumentId).isNull()
        assertThat(lookup.case("not-a-uuid")).isNull()
        verify(documentRepository).findCase(caseId)
        verifyNoMoreInteractions(documentRepository)
    }

    private fun row(
        id: UUID,
        type: BlueprintType,
        key: String,
        caseDocumentId: UUID? = null,
    ) = CaseRow(
        documentId = id,
        blueprintType = type,
        blueprintKey = key,
        blueprintVersionTag = Semver("1.0.0"),
        assignee = null,
        version = 1,
        caseDocumentId = caseDocumentId,
        caseBlueprintKey = caseDocumentId?.let { "example" },
        caseBlueprintVersionTag = caseDocumentId?.let { Semver("1.0.0") },
        caseAssignee = caseDocumentId?.let { "auditor" },
        caseVersion = caseDocumentId?.let { 3 },
    )
}
