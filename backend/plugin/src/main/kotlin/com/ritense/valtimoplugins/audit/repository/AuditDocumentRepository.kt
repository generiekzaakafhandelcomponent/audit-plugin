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

package com.ritense.valtimoplugins.audit.repository

import com.ritense.document.domain.impl.JsonSchemaDocument
import com.ritense.document.domain.impl.JsonSchemaDocumentId
import com.ritense.valtimoplugins.audit.domain.DocumentContent
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param
import java.util.UUID

interface AuditDocumentRepository : Repository<JsonSchemaDocument, JsonSchemaDocumentId> {
    /** Selects only the columns an event needs, never the document content. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.repository.CaseRow(
            d.id.id,
            d.documentDefinitionId.blueprintId.blueprintType,
            d.documentDefinitionId.blueprintId.blueprintKey,
            d.documentDefinitionId.blueprintId.blueprintVersionTag,
            d.assigneeId,
            CAST(d.version AS Long),
            b.caseDocumentId,
            c.documentDefinitionId.blueprintId.blueprintKey,
            c.documentDefinitionId.blueprintId.blueprintVersionTag,
            c.assigneeId,
            CAST(c.version AS Long)
        )
        FROM JsonSchemaDocument d
        LEFT JOIN BuildingBlockInstance b ON b.documentId = d.id.id
        LEFT JOIN JsonSchemaDocument c ON c.id.id = b.caseDocumentId
        WHERE d.id.id = :documentId
        """,
    )
    fun findCase(
        @Param("documentId") documentId: UUID,
    ): CaseRow?

    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.DocumentContent(d.content.content, CAST(d.version AS Long))
        FROM JsonSchemaDocument d
        WHERE d.id.id = :documentId
        """,
    )
    fun findContent(
        @Param("documentId") documentId: UUID,
    ): DocumentContent?
}
