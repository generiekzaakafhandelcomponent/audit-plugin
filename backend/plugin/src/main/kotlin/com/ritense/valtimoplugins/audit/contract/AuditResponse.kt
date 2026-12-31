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

package com.ritense.valtimoplugins.audit.contract

import com.ritense.valtimoplugins.audit.request.CapturedBody
import jakarta.servlet.http.HttpServletResponse
import org.springframework.http.HttpHeaders
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * The final response as a contract sees it: a copy taken when the response was complete, plus a copy of
 * its JSON body. A copy, not the servlet response: see [AuditRequest].
 */
class AuditResponse(
    /** As set on the response; see `AuditExchange.status` for the status the client got. */
    val status: Int,
    val contentType: String?,
    val headers: HttpHeaders,
    private val body: CapturedBody?,
) {
    /** The first value of a header, e.g. `Content-Disposition` of a download. */
    fun header(name: String): String? = headers.getFirst(name)

    /** The JSON body; null without one or for a non-JSON response. Throws when larger than the cap. */
    fun json(objectMapper: ObjectMapper): JsonNode? = body?.json(objectMapper)

    companion object {
        /** Copies the final [response]; [body] is the copy of its JSON body. */
        fun of(
            response: HttpServletResponse,
            body: CapturedBody?,
        ): AuditResponse {
            val headers = HttpHeaders()
            response.headerNames.orEmpty().filterNotNull().distinct().forEach { name ->
                headers.addAll(name, response.getHeaders(name)?.toList().orEmpty())
            }
            return AuditResponse(
                status = response.status,
                contentType = response.contentType,
                headers = HttpHeaders.readOnlyHttpHeaders(headers),
                body = body,
            )
        }
    }
}
