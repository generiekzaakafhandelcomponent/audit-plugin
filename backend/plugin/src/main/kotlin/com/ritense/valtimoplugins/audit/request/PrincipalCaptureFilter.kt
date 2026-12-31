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
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.filter.GenericFilterBean

/**
 * Runs inside the security chain. Keeps the [org.springframework.security.core.Authentication] after the
 * rest of the chain, while the security context still exists: also covers requests a later security
 * filter rejects. Stores it as it is; the contract reads what it needs from it.
 */
class PrincipalCaptureFilter : GenericFilterBean() {
    override fun doFilter(
        request: ServletRequest,
        response: ServletResponse,
        chain: FilterChain,
    ) {
        try {
            chain.doFilter(request, response)
        } finally {
            // Guarded: runs for every request, and must not replace the exception the chain ended with.
            try {
                capture(request)
            } catch (e: Exception) {
                log.warn(e) { "Audit could not keep the authentication of the request" }
            }
        }
    }

    private fun capture(request: ServletRequest) {
        if (request.getAttribute(AUTHENTICATION_ATTRIBUTE) != null) return
        SecurityContextHolder.getContext().authentication?.let { request.setAttribute(AUTHENTICATION_ATTRIBUTE, it) }
    }

    companion object {
        private val log = KotlinLogging.logger {}

        val AUTHENTICATION_ATTRIBUTE: String = PrincipalCaptureFilter::class.java.name + ".authentication"
    }
}
