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

import tools.jackson.databind.JsonNode
import tools.jackson.databind.node.JsonNodeFactory
import tools.jackson.databind.node.ObjectNode
import java.math.BigDecimal
import java.math.BigInteger
import java.net.URI
import java.net.URL
import java.time.temporal.TemporalAccessor
import java.util.UUID

/**
 * Collects the fields of one audit event while a contract renders it. Setting a field replaces the
 * earlier value; `null` removes it. A field name is taken literally, also with a dot in it; use
 * [removeNested] for a nested field. Knows no field names: those belong to the contract.
 *
 * Takes JSON values only, see [set]: the contract decides the shape of every value, so no object is
 * turned into JSON in a way nobody chose.
 */
class AuditEventBuilder {
    private val fields: ObjectNode = NODES.objectNode()

    operator fun get(field: String): JsonNode? = fields.get(field)

    fun has(field: String): Boolean = fields.has(field)

    /** The value of a string field, else null. */
    fun text(field: String): String? = fields.get(field)?.takeIf { it.isString }?.stringValue()

    /**
     * Sets a field; `null` removes it. [value] is a string, number, boolean, map, list, array or
     * [JsonNode], nested as deep as needed. An enum becomes its name; a UUID, URI, URL or date its text.
     * Throws [IllegalArgumentException] for anything else, e.g. a domain object: turn it into a map.
     */
    operator fun set(
        field: String,
        value: Any?,
    ) {
        if (value == null) fields.remove(field) else fields.set(field, json(value))
    }

    fun field(
        field: String,
        value: Any?,
    ): AuditEventBuilder = apply { set(field, value) }

    /** Removes a field by its name, as [set] takes it: `remove("a.b")` removes the field named `a.b`. */
    fun remove(field: String) {
        fields.remove(field)
    }

    /** Removes a nested field: `removeNested("client", "user_agent")`. Does nothing when a parent is missing. */
    fun removeNested(vararg path: String) {
        require(path.isNotEmpty()) { "No field to remove" }
        var parent: JsonNode? = fields
        path.dropLast(1).forEach { parent = parent?.get(it) }
        (parent as? ObjectNode)?.remove(path.last())
    }

    /** A copy: later changes to the builder do not affect it. */
    fun build(): ObjectNode = fields.deepCopy()

    companion object {
        private val NODES = JsonNodeFactory.instance

        private fun json(value: Any?): JsonNode =
            when (value) {
                null -> NODES.nullNode()
                is JsonNode -> value.deepCopy()
                is CharSequence -> NODES.stringNode(value.toString())
                is Boolean -> NODES.booleanNode(value)
                is Int -> NODES.numberNode(value)
                is Long -> NODES.numberNode(value)
                is Short -> NODES.numberNode(value)
                is Byte -> NODES.numberNode(value)
                is Double -> NODES.numberNode(value)
                is Float -> NODES.numberNode(value)
                is BigDecimal -> NODES.numberNode(value)
                is BigInteger -> NODES.numberNode(value)
                is Enum<*> -> NODES.stringNode(value.name)
                is UUID, is URI, is URL, is TemporalAccessor -> NODES.stringNode(value.toString())
                is ByteArray -> NODES.binaryNode(value)
                is Map<*, *> ->
                    NODES.objectNode().also { node -> value.forEach { (k, v) -> node.set(k.toString(), json(v)) } }
                is Iterable<*> -> NODES.arrayNode().also { node -> value.forEach { node.add(json(it)) } }
                is Array<*> -> NODES.arrayNode().also { node -> value.forEach { node.add(json(it)) } }
                else -> throw IllegalArgumentException(
                    "Not a JSON value: ${value.javaClass.name}. Turn it into a map, list or string first",
                )
            }
    }
}
