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
import com.ritense.valtimoplugins.audit.request.RouteResolver
import jakarta.servlet.http.HttpServletRequest
import org.springframework.http.HttpHeaders
import org.springframework.util.MultiValueMap
import org.springframework.web.util.UriComponentsBuilder
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.net.URLDecoder

/**
 * The request as a contract sees it: a copy taken when the request arrived, plus a copy of its JSON body.
 * A copy, not the servlet request: [AuditContract.render] runs after the response is sent, when the
 * container has recycled the servlet request. Need more of the request? Add it here, read on arrival.
 */
class AuditRequest(
    val method: String,
    /** The path within the application, e.g. `/api/v1/document/1234/assign`. Not decoded. */
    val path: String,
    /** Empty for an application at the root. */
    val contextPath: String,
    /** The raw query string, without `?`; null without one. */
    val queryString: String?,
    val headers: HttpHeaders,
    val contentType: String?,
    /** The address of the client or the last proxy. */
    val remoteAddr: String?,
    private val body: CapturedBody?,
) {
    private val queryParams: MultiValueMap<String, String> by lazy {
        UriComponentsBuilder
            .newInstance()
            .query(queryString.orEmpty())
            .build()
            .queryParams
    }

    /** The first value of a header; null without one. */
    fun header(name: String): String? = headers.getFirst(name)

    /** The first value of a query parameter, decoded. */
    fun query(name: String): String? = queryParams.getFirst(name)?.let { URLDecoder.decode(it, Charsets.UTF_8) }

    /** The JSON body; null without one. Throws when the body is larger than the cap. */
    fun json(objectMapper: ObjectMapper): JsonNode? = body?.json(objectMapper)

    companion object {
        /** Copies [http] on arrival; [body] is the copy of its JSON body. */
        fun of(
            http: HttpServletRequest,
            body: CapturedBody?,
        ): AuditRequest {
            val headers = HttpHeaders()
            http.headerNames?.toList()?.filterNotNull()?.forEach { name ->
                headers.addAll(name, http.getHeaders(name)?.toList().orEmpty())
            }
            return AuditRequest(
                method = http.method.orEmpty(),
                path = RouteResolver.pathWithinApplication(http),
                contextPath = http.contextPath.orEmpty(),
                queryString = http.queryString,
                headers = HttpHeaders.readOnlyHttpHeaders(headers),
                contentType = http.contentType,
                remoteAddr = http.remoteAddr,
                body = body,
            )
        }
    }
}
