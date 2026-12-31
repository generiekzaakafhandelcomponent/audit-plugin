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

import java.io.ByteArrayOutputStream

/**
 * Keeps the first [limit] bytes written; once more arrive, drops the copy and flags [overflowed]. Never
 * throws from [record]: it runs inside the response's own writes.
 */
class BoundedCopy(
    private val limit: Int,
) {
    private val copy = ByteArrayOutputStream()

    @Volatile
    var overflowed = false
        private set

    fun content(): ByteArray = synchronized(copy) { copy.toByteArray() }

    fun clear() =
        synchronized(copy) {
            copy.reset()
            overflowed = false
        }

    /** Drops the copy for good, e.g. when it can't be made: [overflowed], so nobody reads a partial body. */
    fun abandon() =
        synchronized(copy) {
            overflowed = true
            // Unusable once incomplete: free it rather than hold it until the event is rendered.
            copy.reset()
        }

    fun record(
        bytes: ByteArray,
        offset: Int,
        length: Int,
    ) = synchronized(copy) {
        if (overflowed) return
        if (length > limit - copy.size()) return abandon()
        try {
            copy.write(bytes, offset, length)
        } catch (_: RuntimeException) {
            abandon()
        }
    }
}
