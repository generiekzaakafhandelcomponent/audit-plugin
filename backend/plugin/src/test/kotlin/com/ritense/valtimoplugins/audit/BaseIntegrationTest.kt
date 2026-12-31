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

package com.ritense.valtimoplugins.audit

import com.ritense.authorization.AuthorizationContext.Companion.runWithoutAuthorization
import com.ritense.document.domain.impl.request.NewDocumentRequest
import com.ritense.outbox.repository.OutboxMessageRepository
import com.ritense.plugin.service.PluginService
import com.ritense.processdocument.domain.impl.request.NewDocumentAndStartProcessRequest
import com.ritense.processdocument.service.ProcessDocumentService
import com.ritense.testutilscommon.junit.extension.LiquibaseRunnerExtension
import com.ritense.valtimo.contract.authentication.UserManagementService
import com.ritense.valtimo.contract.authentication.model.ValtimoUserBuilder
import com.ritense.valtimo.contract.mail.MailSender
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.plugin.AuditConfigurationCache
import com.ritense.valtimoplugins.audit.plugin.AuditPlugin
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.extension.ExtendWith
import org.mockito.kotlin.whenever
import org.operaton.bpm.engine.TaskService
import org.springframework.beans.factory.ObjectProvider
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.boot.test.context.SpringBootTest
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc
import org.springframework.data.domain.Sort
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt
import org.springframework.test.context.bean.override.mockito.MockitoBean
import org.springframework.test.context.junit.jupiter.SpringExtension
import org.springframework.test.web.servlet.MockMvc
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import tools.jackson.databind.node.ObjectNode

@SpringBootTest(classes = [TestApplication::class])
@AutoConfigureMockMvc
@ExtendWith(value = [SpringExtension::class, LiquibaseRunnerExtension::class])
@Tag("integration")
abstract class BaseIntegrationTest : BaseTest() {
    @MockitoBean
    lateinit var userManagementService: UserManagementService

    @MockitoBean
    lateinit var mailSender: MailSender

    @Autowired
    lateinit var mockMvc: MockMvc

    @Autowired
    lateinit var outboxMessages: ObjectProvider<OutboxMessageRepository>

    @Autowired
    lateinit var objectMapper: ObjectMapper

    @Autowired
    lateinit var transactionManager: PlatformTransactionManager

    @Autowired
    lateinit var pluginService: PluginService

    @Autowired
    lateinit var configurationCache: AuditConfigurationCache

    @Autowired
    lateinit var processDocumentService: ProcessDocumentService

    @Autowired
    lateinit var taskService: TaskService

    @BeforeEach
    fun mockUsers() {
        val actor =
            ValtimoUserBuilder()
                .id(SUBJECT)
                .username(USERNAME)
                .email(EMAIL)
                .firstName("Test")
                .lastName("Auditor")
                .build()
        val colleague =
            ValtimoUserBuilder()
                .id(COLLEAGUE_ID)
                .username(COLLEAGUE_USERNAME)
                .email("collega@example.org")
                .firstName("C")
                .lastName("C")
                .build()
        whenever(userManagementService.currentUser).thenReturn(actor)
        whenever(userManagementService.currentUserId).thenReturn(SUBJECT)
        whenever(userManagementService.findById(SUBJECT)).thenReturn(actor)
        whenever(userManagementService.findById(COLLEAGUE_ID)).thenReturn(colleague)
        whenever(userManagementService.findByUsername(USERNAME)).thenReturn(actor)
        whenever(userManagementService.findByUsername(COLLEAGUE_USERNAME)).thenReturn(colleague)
    }

    fun transaction(block: () -> Unit) = TransactionTemplate(transactionManager).executeWithoutResult { block() }

    fun clearOutbox() = transaction { outboxMessages.ifAvailable?.deleteAll() }

    fun configureAudit(active: Boolean = true) {
        removeAuditConfiguration()
        val properties: ObjectNode = objectMapper.valueToTree(mapOf("active" to active))
        runWithoutAuthorization { pluginService.createPluginConfiguration("Audit", properties, AuditPlugin.PLUGIN_KEY) }
    }

    fun removeAuditConfiguration() {
        runWithoutAuthorization {
            pluginService.findPluginConfigurations(AuditPlugin::class.java).forEach {
                pluginService.deletePluginConfiguration(it.id)
            }
        }
    }

    /** The CloudEvents of audit events in the outbox, oldest first. */
    fun auditCloudEvents(): List<JsonNode> =
        outboxMessages
            .getObject()
            .findAll(Sort.by("createdOn"))
            .map { objectMapper.readTree(it.message) }
            .filter { it.get("type").asString() == AuditEnvelope.TYPE }

    fun auditEvents(): List<JsonNode> = auditCloudEvents().map { it.at("/data/result") }

    fun singleEvent(): JsonNode {
        val events = auditEvents()
        assertThat(events).hasSize(1)
        return events.single()
    }

    fun user(vararg roles: String = arrayOf("ROLE_USER", "ROLE_ADMIN")) =
        jwt()
            .jwt { it.subject(SUBJECT).claim("preferred_username", USERNAME).claim("email", EMAIL) }
            .authorities(roles.map { SimpleGrantedAuthority(it) })

    fun createCase(name: String = "Jan Jansen"): TestCase {
        val content = objectMapper.valueToTree<JsonNode>(mapOf("name" to name, "status" to "nieuw"))
        val result =
            runWithoutAuthorization {
                processDocumentService.newDocumentAndStartProcess(
                    NewDocumentAndStartProcessRequest(
                        "example-process",
                        NewDocumentRequest("example", "example", "1.0.0", content),
                    ),
                )
            }
        assertThat(result.errors()).isEmpty()
        val processInstanceId = result.resultingProcessInstanceId().get().toString()
        val taskId =
            taskService
                .createTaskQuery()
                .processInstanceId(processInstanceId)
                .singleResult()!!
                .id
        return TestCase(
            result
                .resultingDocument()
                .get()
                .id()
                .toString(),
            processInstanceId,
            taskId,
        )
    }

    companion object {
        const val SUBJECT = "6f1c2a3e-0000-4000-8000-000000000001"
        const val USERNAME = "auditor"
        const val EMAIL = "auditor@example.org"
        const val COLLEAGUE_ID = "6f1c2a3e-0000-4000-8000-000000000002"
        const val COLLEAGUE_USERNAME = "collega"
        const val TRACEPARENT = "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01"
    }
}
