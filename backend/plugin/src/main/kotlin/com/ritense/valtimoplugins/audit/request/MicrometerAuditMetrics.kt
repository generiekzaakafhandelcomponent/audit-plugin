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

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import io.micrometer.core.instrument.Counter
import io.micrometer.core.instrument.MeterRegistry
import org.springframework.stereotype.Component

@Component
@SkipComponentScan
class MicrometerAuditMetrics(
    private val registry: MeterRegistry,
) : AuditMetrics {
    private val sendFailures: Counter =
        Counter
            .builder(SEND_FAILURES)
            .description("Audit events that could not be written to the outbox")
            .register(registry)

    override fun sendFailed() = sendFailures.increment()

    override fun enrichmentFailed(enricher: String) =
        Counter
            .builder(ENRICHMENT_FAILURES)
            .description("Audit events sent with enrichment: partial")
            .tag("enricher", enricher)
            .register(registry)
            .increment()

    companion object {
        const val SEND_FAILURES = "valtimo.audit.events.send.failures"
        const val ENRICHMENT_FAILURES = "valtimo.audit.events.enrichment.failures"
    }
}
