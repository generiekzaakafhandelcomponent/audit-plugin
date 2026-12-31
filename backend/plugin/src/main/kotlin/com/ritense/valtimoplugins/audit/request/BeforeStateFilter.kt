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

import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletResponse
import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.GenericFilterBean

/**
 * Runs inside the security chain, after authentication: reads the contract's before-state ([PendingBefore])
 * of a selected request, only when its user is authenticated. So an anonymous caller can't make the audit
 * query the database, and a request a later filter denies still gets its before-state. Fail-open.
 */
class BeforeStateFilter : GenericFilterBean() {
    override fun doFilter(
        request: ServletRequest,
        response: ServletResponse,
        chain: FilterChain,
    ) {
        try {
            val pending = request.getAttribute(PendingBefore.ATTRIBUTE) as? PendingBefore
            if (pending != null && isAuthenticated(SecurityContextHolder.getContext().authentication)) pending.read()
        } catch (e: Throwable) {
            if (isFatal(e)) throw e
            log.warn(e) { "Audit could not read the state before the request" }
        }
        chain.doFilter(request, response)
    }

    companion object {
        private val log = KotlinLogging.logger {}

        fun isAuthenticated(authentication: Authentication?): Boolean =
            authentication != null &&
                authentication.isAuthenticated &&
                authentication !is AnonymousAuthenticationToken
    }
}
