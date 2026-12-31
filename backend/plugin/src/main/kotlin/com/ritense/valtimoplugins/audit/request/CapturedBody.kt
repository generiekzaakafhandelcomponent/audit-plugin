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

import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/** A copy of a body: [content] holds at most the cap; [overflowed] when the body was larger. */
class CapturedBody(
    val content: ByteArray,
    val overflowed: Boolean,
) {
    /** The body as JSON; null when empty. Throws when the body is larger than the cap. */
    fun json(objectMapper: ObjectMapper): JsonNode? {
        if (content.isEmpty() && !overflowed) return null
        check(!overflowed) { "The body is larger than the cap" }
        return objectMapper.readTree(content)
    }
}
