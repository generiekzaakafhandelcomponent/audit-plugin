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

import tools.jackson.databind.JsonNode

/** JSON pointers of changed leaves between two documents. */
object JsonPaths {
    private const val MAX_PATHS = 200

    fun changed(
        before: JsonNode?,
        after: JsonNode?,
    ): List<String> {
        val paths = mutableListOf<String>()
        diff("", before, after, paths)
        return paths.take(MAX_PATHS)
    }

    private fun diff(
        path: String,
        before: JsonNode?,
        after: JsonNode?,
        paths: MutableList<String>,
    ) {
        if (paths.size >= MAX_PATHS) return
        val a = before?.takeUnless { it.isMissingNode }
        val b = after?.takeUnless { it.isMissingNode }
        when {
            a != null && b != null && a.isObject && b.isObject ->
                (a.propertyNames() + b.propertyNames()).distinct().forEach { key ->
                    diff("$path/${escape(key)}", a.get(key), b.get(key), paths)
                }
            a != null && b != null && a.isArray && b.isArray ->
                (0 until maxOf(a.size(), b.size())).forEach { diff("$path/$it", a.get(it), b.get(it), paths) }
            a != b -> paths += path.ifEmpty { "/" }
        }
    }

    private fun escape(key: String) = key.replace("~", "~0").replace("/", "~1")
}
