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

package com.ritense.valtimoplugins.audit.plugin

import com.ritense.plugin.annotation.Plugin
import com.ritense.plugin.annotation.PluginEvent
import com.ritense.plugin.annotation.PluginProperty
import com.ritense.plugin.domain.EventType
import com.ritense.plugin.domain.PluginConfigurationId
import com.ritense.plugin.service.PluginService

/**
 * Sends one audit event per selected HTTP request through the Valtimo outbox. Has no actions: the
 * configuration only switches it on and selects requests. One configuration per installation.
 */
@Plugin(
    key = AuditPlugin.PLUGIN_KEY,
    title = "Audit Plugin",
    description = "Sends an audit event per HTTP request to the Valtimo outbox",
)
open class AuditPlugin(
    private val pluginService: PluginService,
    private val configurationId: PluginConfigurationId,
) {
    @PluginProperty(key = "active", secret = false)
    var active: Boolean = true

    @PluginEvent(invokedOn = [EventType.CREATE, EventType.UPDATE])
    fun validate() {
        val others = pluginService.findPluginConfigurations(AuditPlugin::class.java).filter { it.id != configurationId }
        require(others.isEmpty()) {
            "Only one Audit plugin configuration is allowed; '${others.first().title}' already exists"
        }
    }

    companion object {
        const val PLUGIN_KEY = "audit"
    }
}
