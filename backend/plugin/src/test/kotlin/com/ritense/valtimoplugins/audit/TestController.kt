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

package com.ritense.valtimoplugins.audit

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import org.springframework.http.HttpStatus
import org.springframework.security.access.AccessDeniedException
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.server.ResponseStatusException
import java.util.concurrent.Callable

@RestController
@RequestMapping(TestApplication.BASE)
@SkipComponentScan
class TestController {
    @GetMapping("/document/{documentId}")
    @EndpointDescription(en = "Get test document", nl = "Testdocument ophalen")
    fun get(
        @PathVariable documentId: String,
    ) = mapOf("documentId" to documentId)

    @GetMapping("/document/{documentId}/owner/{email}")
    fun owner(
        @PathVariable documentId: String,
        @PathVariable email: String,
    ) = mapOf("documentId" to documentId)

    @GetMapping("/admin/{documentId}")
    fun admin(
        @PathVariable documentId: String,
    ) = mapOf("documentId" to documentId)

    @GetMapping("/denied/{documentId}")
    fun denied(
        @PathVariable documentId: String,
    ): Map<String, String> = throw AccessDeniedException("denied")

    @GetMapping("/missing/{documentId}")
    fun missing(
        @PathVariable documentId: String,
    ): Map<String, String> = throw ResponseStatusException(HttpStatus.NOT_FOUND)

    @GetMapping("/failing")
    fun failing(): Map<String, String> = throw IllegalStateException("personal data 999990019 in message")

    @GetMapping("/excluded")
    fun excluded() = mapOf("ok" to true)

    @GetMapping("/async")
    fun async(): Callable<Map<String, Boolean>> = Callable { mapOf("ok" to true) }
}
