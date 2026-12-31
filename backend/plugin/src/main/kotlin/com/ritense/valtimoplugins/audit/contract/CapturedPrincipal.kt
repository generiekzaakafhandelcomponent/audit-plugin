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

import org.springframework.security.authentication.AnonymousAuthenticationToken
import org.springframework.security.core.Authentication
import tools.jackson.databind.ObjectMapper
import java.util.Base64

/**
 * Who made a request, derived from the raw [Authentication] by [of]. [name] is the Valtimo login (email).
 * [claims] holds every claim of the token; [claim] reads one as text, e.g. `claim("azp")` for the client.
 */
data class CapturedPrincipal(
    val name: String,
    val roles: Set<String>,
    /**
     * All claims of the token; empty without one. From a raw token: JSON types (String, Number, Boolean,
     * List, Map). From a Spring Security `Jwt`: as it holds them, e.g. `Instant` for `exp`.
     */
    val claims: Map<String, Any?> = emptyMap(),
) {
    /** Keycloak `sub`. */
    val subject: String? get() = claim("sub")

    /** Keycloak `preferred_username`. */
    val username: String? get() = claim("preferred_username")

    /** A claim as text: a string as it is, another single value through `toString()`; null for a list or map. */
    fun claim(name: String): String? =
        when (val value = claims[name]) {
            null, is Collection<*>, is Map<*, *> -> null
            is String -> value
            else -> value.toString()
        }

    companion object {
        private const val JWT_CLASS = "org.springframework.security.oauth2.jwt.Jwt"

        /**
         * Null when the request was anonymous or not authenticated, or has no name at all. [objectMapper]
         * decodes a raw token. Without a name from the authentication the `sub` claim is the name.
         */
        fun of(
            authentication: Authentication?,
            objectMapper: ObjectMapper,
        ): CapturedPrincipal? {
            if (authentication == null ||
                !authentication.isAuthenticated ||
                authentication is AnonymousAuthenticationToken
            ) {
                return null
            }
            val claims = claims(authentication, objectMapper)
            val name = authentication.name ?: claims["sub"]?.toString() ?: return null
            return CapturedPrincipal(
                name = name,
                roles =
                    authentication.authorities
                        .orEmpty()
                        .mapNotNull { it?.authority }
                        .toSet(),
                claims = claims,
            )
        }

        // The token was validated by the security chain; only read its claims.
        private fun claims(
            authentication: Authentication,
            objectMapper: ObjectMapper,
        ): Map<String, Any?> =
            try {
                when (val credentials = authentication.credentials) {
                    is String -> decode(credentials, objectMapper)
                    else -> jwtClaims(credentials) ?: jwtClaims(authentication.principal).orEmpty()
                }
            } catch (_: Exception) {
                emptyMap()
            }

        // Spring Security Jwt, without a compile dependency on the OAuth2 modules.
        @Suppress("UNCHECKED_CAST")
        private fun jwtClaims(value: Any?): Map<String, Any?>? {
            if (value == null || value.javaClass.name != JWT_CLASS) return null
            return value.javaClass.getMethod("getClaims").invoke(value) as? Map<String, Any?>
        }

        @Suppress("UNCHECKED_CAST")
        private fun decode(
            token: String,
            objectMapper: ObjectMapper,
        ): Map<String, Any?> {
            val parts = token.split('.')
            if (parts.size != 3) return emptyMap()
            return objectMapper.readValue(
                Base64.getUrlDecoder().decode(parts[1]),
                Map::class.java,
            ) as? Map<String, Any?>
                ?: emptyMap()
        }
    }
}
