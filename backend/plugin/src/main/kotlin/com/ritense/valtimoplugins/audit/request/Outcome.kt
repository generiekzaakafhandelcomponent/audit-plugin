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

/**
 * What an HTTP status means for an audit event: a shared helper, worded by each contract. [CLIENT_ERROR] is
 * any 4xx except 401/403, e.g. 400, 404, 409: nothing was shown or changed and it is no denial.
 */
enum class Outcome {
    SUCCESS,
    DENIED,
    ERROR,
    CLIENT_ERROR,
    ;

    companion object {
        fun of(status: Int): Outcome =
            when {
                status < 400 -> SUCCESS
                status == 401 || status == 403 -> DENIED
                status < 500 -> CLIENT_ERROR
                else -> ERROR
            }
    }
}
