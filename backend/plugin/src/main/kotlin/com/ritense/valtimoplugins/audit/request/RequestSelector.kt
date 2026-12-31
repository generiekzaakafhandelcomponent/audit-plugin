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

import org.springframework.http.HttpMethod
import org.springframework.http.server.PathContainer
import org.springframework.web.util.pattern.PathPatternParser

/**
 * Patterns use Spring's `PathPattern` syntax against the path without context path or query string.
 * A pattern may start with an HTTP method: `POST /api/v1/permissions`.
 */
class RequestSelector(
    includePatterns: List<String>,
    excludePatterns: List<String>,
) {
    private val includes = includePatterns.map(::parse)
    private val excludes = excludePatterns.map(::parse)

    fun isSelected(
        method: String,
        path: String,
    ): Boolean {
        val container = PathContainer.parsePath(path)
        return includes.any { it.matches(method, container) } && excludes.none { it.matches(method, container) }
    }

    companion object {
        private val WHITESPACE = Regex("\\s+")
        private val METHODS = HttpMethod.values().map { it.name() }.toSet()

        /** Throws [IllegalArgumentException] for an unknown method or a pattern that does not parse. */
        fun parse(rule: String): RequestRule {
            val parts = rule.trim().split(WHITESPACE, limit = 2)
            require(parts[0].isNotEmpty()) { "Empty pattern" }
            val (method, pattern) =
                if (parts.size == 2) {
                    val method = parts[0].uppercase()
                    require(method in METHODS) { "Unknown HTTP method '${parts[0]}' in pattern '$rule'" }
                    method to parts[1]
                } else {
                    null to parts[0]
                }
            require(pattern.startsWith("/")) { "Pattern '$rule' must start with '/'" }
            val parsed =
                try {
                    PathPatternParser.defaultInstance.parse(pattern)
                } catch (e: Exception) {
                    throw IllegalArgumentException("Pattern '$rule' is not a valid path pattern: ${e.message}", e)
                }
            return RequestRule(method, parsed)
        }
    }
}
