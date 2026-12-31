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

import com.ritense.outbox.domain.BaseEvent
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import tools.jackson.databind.node.ObjectNode

/** The outbox event: the envelope a contract returned, around the event it rendered. */
class AuditRequestEvent(
    requestId: String,
    envelope: AuditEnvelope,
    result: ObjectNode,
) : BaseEvent(
        type = envelope.type,
        userId = envelope.userId,
        roles = envelope.roles,
        resultType = envelope.resultType,
        resultId = requestId,
        result = result,
    )
