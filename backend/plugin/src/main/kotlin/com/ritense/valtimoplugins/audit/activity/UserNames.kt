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
import com.ritense.valtimo.contract.authentication.UserManagementService
import io.github.oshai.kotlinlogging.KotlinLogging
import org.springframework.beans.factory.ObjectProvider
import org.springframework.stereotype.Component

/** Turns the Keycloak user id of an assignment request into the username Valtimo stores as assignee. */
@Component
@SkipComponentScan
class UserNames(
    private val userManagementService: ObjectProvider<UserManagementService>,
) {
    /** Null when the user is unknown or the lookup fails. */
    fun username(userId: String): String? =
        try {
            userManagementService.ifAvailable?.findById(userId)?.username
        } catch (e: Exception) {
            logger.debug(e) { "Could not look up the username of an assignee" }
            null
        }

    /** Empty stays empty (unassigned); an unknown user keeps the id, so the event still says who. */
    fun usernameOrId(userId: String): String = if (userId.isEmpty()) userId else username(userId) ?: userId

    companion object {
        private val logger = KotlinLogging.logger {}
    }
}
