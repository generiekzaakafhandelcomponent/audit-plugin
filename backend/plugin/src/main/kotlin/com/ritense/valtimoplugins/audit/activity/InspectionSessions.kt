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

package com.ritense.valtimoplugins.audit.activity

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import org.springframework.stereotype.Component
import java.time.Clock
import java.time.Duration

/**
 * Whether a request is the first of an inspection: no inspection request by the same actor on the
 * same case within [window]. In memory per replica; another replica may count a second opening.
 */
@Component
@SkipComponentScan
class InspectionSessions(
    private val window: Duration = Duration.ofMinutes(30),
    private val clock: Clock = Clock.systemUTC(),
    private val maxEntries: Int = 10_000,
) {
    private val lastSeen = LruMap<String, Long>(maxEntries)

    @Synchronized
    fun touch(
        actor: String,
        caseDocumentId: String,
    ): Boolean {
        val now = clock.millis()
        val previous = lastSeen.put("$actor|$caseDocumentId", now)
        return previous == null || now - previous > window.toMillis()
    }
}
