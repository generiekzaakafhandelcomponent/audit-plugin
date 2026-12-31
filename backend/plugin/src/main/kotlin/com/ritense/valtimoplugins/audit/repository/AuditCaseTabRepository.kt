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

import com.ritense.case.domain.CaseTab
import com.ritense.case.domain.CaseTabId
import com.ritense.case.domain.CaseTabType
import com.ritense.valtimoplugins.audit.domain.TabRef
import org.semver4j.Semver
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param

interface AuditCaseTabRepository : Repository<CaseTab, CaseTabId> {
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.TabRef(t.id.key, t.name)
        FROM CaseTab t
        WHERE t.id.caseDefinitionId.key = :caseDefinitionKey
        AND t.id.caseDefinitionId.versionTag = :versionTag
        AND t.id.key = :tabKey
        """,
    )
    fun findTab(
        @Param("caseDefinitionKey") caseDefinitionKey: String,
        @Param("versionTag") versionTag: Semver,
        @Param("tabKey") tabKey: String,
    ): TabRef?

    /** The tabs of a case definition showing [contentKey], e.g. the FORMIO tabs of one form. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.TabRef(t.id.key, t.name)
        FROM CaseTab t
        WHERE t.id.caseDefinitionId.key = :caseDefinitionKey
        AND t.id.caseDefinitionId.versionTag = :versionTag
        AND t.type = :type
        AND t.contentKey = :contentKey
        ORDER BY t.tabOrder
        """,
    )
    fun findTabsByContent(
        @Param("caseDefinitionKey") caseDefinitionKey: String,
        @Param("versionTag") versionTag: Semver,
        @Param("type") type: CaseTabType,
        @Param("contentKey") contentKey: String,
    ): List<TabRef>
}
