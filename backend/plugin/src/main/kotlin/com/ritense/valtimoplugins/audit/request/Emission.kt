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

import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import jakarta.servlet.http.HttpServletRequest

/** One request on its way to an audit event: per-request data only, no beans. */
class Emission(
    val context: RequestContext,
    /** The servlet request: read only on the request thread, until the exchange is captured. */
    val http: HttpServletRequest,
    val request: AuditRequest,
    /** The servlet response: read only on the request thread, until the exchange is captured. */
    val response: TeeResponseWrapper,
    /** What [AuditContract.before] read inside the security chain. Its value goes to [AuditContract.render]. */
    val before: PendingBefore,
    /** The logging MDC of the request thread. */
    val mdc: Map<String, String>,
)
