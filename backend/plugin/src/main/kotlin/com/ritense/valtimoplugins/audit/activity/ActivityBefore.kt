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

/**
 * What [ValtimoActivities.before] read before the request, e.g. the case with its assignee before a
 * reassignment. Opaque: keep it in a contract's before-state and pass it to [ValtimoActivities.recognize].
 */
class ActivityBefore internal constructor(
    internal val state: Any?,
    /** True when reading failed: [ValtimoActivities.recognize] then throws. */
    internal val failed: Boolean = false,
)
