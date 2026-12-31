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

import com.ritense.processlink.domain.ActivityTypeWithEventName
import com.ritense.processlink.domain.ProcessLink
import com.ritense.valtimoplugins.audit.domain.FormRef
import com.ritense.valtimoplugins.audit.domain.ProcessLinkRef
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.Repository
import org.springframework.data.repository.query.Param
import java.util.UUID

interface AuditProcessLinkRepository : Repository<ProcessLink, UUID> {
    /** Name and JSON of the form a form process link shows. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.FormRef(f.name, f.formDefinition)
        FROM FormProcessLink l
        JOIN FormIoFormDefinition f ON f.id = l.formDefinitionId
        WHERE l.id = :processLinkId
        """,
    )
    fun findForm(
        @Param("processLinkId") processLinkId: UUID,
    ): FormRef?

    /** Link type and form (form name, or form-flow definition key) of the links of an activity. */
    @Query(
        """
        SELECT new com.ritense.valtimoplugins.audit.domain.ProcessLinkRef(
            l.processLinkType,
            COALESCE(f.name, TREAT(l AS FormFlowProcessLink).formFlowDefinitionKey)
        )
        FROM ProcessLink l
        LEFT JOIN FormIoFormDefinition f ON f.id = TREAT(l AS FormProcessLink).formDefinitionId
        WHERE l.processDefinitionId = :processDefinitionId
        AND l.activityId = :activityId
        AND l.activityType IN :activityTypes
        """,
    )
    fun findLinks(
        @Param("processDefinitionId") processDefinitionId: String,
        @Param("activityId") activityId: String,
        @Param("activityTypes") activityTypes: Collection<ActivityTypeWithEventName>,
    ): List<ProcessLinkRef>
}
