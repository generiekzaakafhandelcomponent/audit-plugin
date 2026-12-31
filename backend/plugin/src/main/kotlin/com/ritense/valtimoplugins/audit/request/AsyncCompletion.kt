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

import jakarta.servlet.AsyncEvent
import jakarta.servlet.AsyncListener
import java.util.concurrent.atomic.AtomicBoolean

/** Sends the event of an async request once, when the container completes it. */
class AsyncCompletion(
    private val emission: Emission,
    private val emit: (Emission, Throwable?) -> Unit,
) : AsyncListener {
    private val completed = AtomicBoolean(false)

    @Volatile
    private var failure: Throwable? = null

    override fun onComplete(event: AsyncEvent) {
        if (completed.compareAndSet(false, true)) {
            emit(emission, failure)
        }
    }

    override fun onTimeout(event: AsyncEvent) = Unit

    // Container follows with onComplete once the status is final.
    override fun onError(event: AsyncEvent) {
        failure = event.throwable
    }

    override fun onStartAsync(event: AsyncEvent) {
        event.asyncContext.addListener(this)
    }
}
