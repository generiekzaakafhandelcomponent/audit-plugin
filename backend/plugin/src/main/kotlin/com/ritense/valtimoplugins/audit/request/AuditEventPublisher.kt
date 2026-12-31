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

import com.ritense.outbox.OutboxService
import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.contract.AuditEventBuilder
import org.springframework.stereotype.Component
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.TransactionTemplate

/**
 * Builds the event once the contract has rendered it and sends it through [OutboxService.send] in its own
 * transaction: the request's transaction is over. With the outbox disabled, Valtimo's local outbox
 * only publishes in-process.
 */
@Component
@SkipComponentScan
class AuditEventPublisher(
    private val outboxService: OutboxService,
    transactionManager: PlatformTransactionManager,
) {
    private val transactionTemplate =
        TransactionTemplate(transactionManager).apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRES_NEW
        }

    fun publish(
        requestId: String,
        envelope: AuditEnvelope,
        event: AuditEventBuilder,
    ) {
        val result = event.build()
        transactionTemplate.executeWithoutResult {
            outboxService.send {
                AuditRequestEvent(requestId, envelope, result)
            }
        }
    }
}
