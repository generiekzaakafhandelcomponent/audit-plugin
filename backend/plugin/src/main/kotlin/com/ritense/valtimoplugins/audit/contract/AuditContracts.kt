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

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimoplugins.audit.request.RequestSelector
import org.springframework.stereotype.Component

/** All contract beans, and the one `valtimo.audit.contract` selects. Fails at startup on an unknown or duplicate id. */
@Component
@SkipComponentScan
class AuditContracts(
    contracts: List<AuditContract<*>>,
    selectedId: String,
) {
    init {
        val duplicates = contracts.groupBy { it.id }.filterValues { it.size > 1 }.keys
        require(duplicates.isEmpty()) { "Several audit contracts have the id ${duplicates.joinToString()}" }
    }

    // Declared after the init block: the duplicate check runs first.
    val active: AuditContract<*> =
        requireNotNull(contracts.singleOrNull { it.id == selectedId }) {
            val available = contracts.map { it.id }.sorted()
            "Unknown audit contract '$selectedId' in valtimo.audit.contract. Available: $available"
        }

    init {
        // Fails at startup on a pattern that does not parse, not on the first request.
        RequestSelector(active.includePatterns, active.excludePatterns)
    }

    companion object {
        const val PROPERTY = "valtimo.audit.contract"
    }
}
