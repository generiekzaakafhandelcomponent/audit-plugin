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
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

/**
 * Submitted values of choice fields (radio, select, select boxes, checkbox) whose options are a
 * fixed list in the form definition. Free-text fields and values outside the list are never taken.
 *
 * As the medewerker saw them: the key is the field label, the value the option label. Several chosen
 * options are joined with ", "; a checkbox gives a Boolean, which the contract words. Without a label,
 * or when two fields share a label, the component key is used instead.
 */
@Component
@SkipComponentScan
class FormChoices(
    private val objectMapper: ObjectMapper,
) {
    fun outcome(
        formDefinition: String,
        submission: JsonNode,
    ): Map<String, Any> {
        val data = submission.get("data")?.takeIf { it.isObject && submission.size() == 1 } ?: submission
        val outcome = linkedMapOf<String, Any>()
        choiceComponents(objectMapper.readTree(formDefinition)).forEach { (key, component) ->
            val value = valueAt(data, key) ?: return@forEach
            val chosen = chosen(component, value) ?: return@forEach
            val label = component.text("label")?.trim()?.takeIf { it.isNotEmpty() && it !in outcome }
            outcome[label ?: key] = chosen
        }
        return outcome
    }

    private fun choiceComponents(node: JsonNode): List<Pair<String, JsonNode>> {
        val found = mutableListOf<Pair<String, JsonNode>>()

        fun walk(current: JsonNode) {
            if (current.isObject) {
                val type = current.get("type")?.takeIf { it.isString }?.stringValue()
                val key = current.get("key")?.takeIf { it.isString }?.stringValue()
                if (type in CHOICE_TYPES && key != null) found += key to current
                current.properties().forEach { (_, child) -> if (child.isContainer) walk(child) }
            } else if (current.isArray) {
                current.values().forEach(::walk)
            }
        }
        walk(node)
        return found
    }

    private fun chosen(
        component: JsonNode,
        value: JsonNode,
    ): Any? {
        if (component.get("type").stringValue() == "checkbox") {
            return value.takeIf { it.isBoolean }?.booleanValue()
        }
        val options = options(component)
        if (options.isEmpty()) return null
        val selected =
            when {
                value.isObject ->
                    value
                        .properties()
                        .filter { (_, selected) -> selected.isBoolean && selected.booleanValue() }
                        .map { it.key }
                value.isArray -> value.values().map { it.asString() }
                value.isValueNode -> listOf(value.asString())
                else -> return null
            }
        if (selected.isEmpty() || !options.keys.containsAll(selected)) return null
        return options.filterKeys { it in selected }.values.joinToString(", ")
    }

    /** Option value to option label, in the order of the form. */
    private fun options(component: JsonNode): Map<String, String> {
        val values = component.get("values")?.takeIf { it.isArray } ?: component.path("data").get("values")
        val options = linkedMapOf<String, String>()
        values?.values()?.forEach { option ->
            val value = option.get("value")?.takeIf { it.isValueNode }?.asString() ?: return@forEach
            options[value] = option.text("label")?.trim()?.takeIf { it.isNotEmpty() } ?: value
        }
        return options
    }

    private fun valueAt(
        data: JsonNode,
        key: String,
    ): JsonNode? {
        data.get(key)?.let { return it.takeUnless { v -> v.isNull } }
        var current: JsonNode? = data
        key.split('.').forEach { current = current?.get(it) }
        return current?.takeUnless { it.isNull || it.isMissingNode }
    }

    companion object {
        private val CHOICE_TYPES = setOf("radio", "select", "selectboxes", "checkbox")
    }
}
