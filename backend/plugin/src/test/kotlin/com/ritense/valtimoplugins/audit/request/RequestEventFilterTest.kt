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

import com.ritense.valtimoplugins.audit.BaseTest
import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.contract.AuditEventBuilder
import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import jakarta.servlet.FilterChain
import jakarta.servlet.ServletRequest
import jakarta.servlet.ServletResponse
import jakarta.servlet.http.HttpServletResponse
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.eq
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import org.slf4j.MDC
import org.springframework.beans.factory.support.StaticListableBeanFactory
import org.springframework.mock.web.MockHttpServletRequest
import org.springframework.mock.web.MockHttpServletResponse
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.Authentication
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import tools.jackson.databind.json.JsonMapper
import java.io.IOException
import java.util.concurrent.Executor
import java.util.concurrent.RejectedExecutionException

class RequestEventFilterTest : BaseTest() {
    private val mapper = JsonMapper()
    private val queued = ArrayDeque<Runnable>()
    private val executor = Executor { queued += it }
    private val publisher = mock<AuditEventPublisher>()
    private val contract = RecordingContract()
    private val filter = filter()

    private fun filter(
        active: () -> Boolean = { true },
        contract: Lazy<AuditContract<*>> = lazyOf(this.contract),
        executor: Executor = this.executor,
    ) = RequestEventFilter(
        active = active,
        routeResolver =
            RouteResolver(
                StaticListableBeanFactory().getBeanProvider(RequestMappingHandlerMapping::class.java),
            ),
        objectMapper = mapper,
        contract = contract,
        publisher = lazyOf(publisher),
        executor = executor,
    )

    @AfterEach
    fun tearDown() {
        MDC.clear()
        SecurityContextHolder.clearContext()
    }

    @Test
    fun `should send the event after the request returns, from a copy of request and response`() {
        val request = jsonRequest()
        val response = MockHttpServletResponse()

        filter.doFilter(request, response, handler())

        // The request is done; nothing is rendered or sent yet.
        assertThat(contract.exchange).isNull()
        assertThat(queued).hasSize(1)
        verify(publisher, never()).publish(any(), any(), any())

        // The container recycles the servlet objects; the event must not notice.
        request.clearAttributes()
        request.addHeader("X-Test", "late")
        request.queryString = "q=late"
        response.setHeader("Location", "/late")

        queued.removeFirst().run()

        val exchange = contract.exchange!!
        assertThat(exchange.request.headers["X-Test"]).containsExactly("early")
        assertThat(exchange.request.query("q")).isEqualTo("early")
        assertThat(
            exchange.request
                .json(mapper)
                ?.get("name")
                ?.stringValue(),
        ).isEqualTo("Jan")
        assertThat(exchange.response.status).isEqualTo(201)
        assertThat(exchange.response.header("Location")).isEqualTo("/cases/1")
        assertThat(
            exchange.response
                .json(mapper)
                ?.get("id")
                ?.stringValue(),
        ).isEqualTo("1")
        assertThat(exchange.principal?.name).isEqualTo("auditor@example.org")
        verify(publisher).publish(eq(exchange.requestId), any(), any())
    }

    @Test
    fun `should render with the request's MDC and authentication, and restore the thread afterwards`() {
        MDC.put("traceId", "0af7651916cd43dd8448eb211c80319c")
        filter.doFilter(jsonRequest(), MockHttpServletResponse(), handler())
        MDC.clear()

        queued.removeFirst().run()

        assertThat(contract.mdcTraceId).isEqualTo("0af7651916cd43dd8448eb211c80319c")
        assertThat(contract.securityName).isEqualTo("auditor@example.org")
        assertThat(MDC.get("traceId")).isNull()
        assertThat(SecurityContextHolder.getContext().authentication).isNull()
    }

    @Test
    fun `should hand what before returned to render, outside the event`() {
        filter.doFilter(jsonRequest(), MockHttpServletResponse(), handler())
        queued.removeFirst().run()

        assertThat(contract.fromBefore).isEqualTo("kept from /api/cases")
        assertThat(contract.event!!.build().toString()).doesNotContain("kept")
    }

    @Test
    fun `should render with null and mark the event partial when before fails`() {
        contract.failBefore = true
        filter.doFilter(jsonRequest(), MockHttpServletResponse(), handler())
        queued.removeFirst().run()

        assertThat(contract.rendered).isTrue()
        assertThat(contract.fromBefore).isNull()
        assertThat(contract.exchange!!.partial).isTrue()
    }

    @Test
    fun `should not throw from the executor when render fails`() {
        contract.failRender = true
        filter.doFilter(jsonRequest(), MockHttpServletResponse(), handler())

        queued.removeFirst().run()

        verify(publisher, never()).publish(any(), any(), any())
    }

    @Test
    fun `should handle the request as normal when the contract cannot be created`() {
        val response = MockHttpServletResponse()

        filter(contract = lazy { error("no contract") }).doFilter(jsonRequest(), response, handler())

        assertThat(response.status).isEqualTo(201)
        assertThat(response.contentAsString).isEqualTo("""{"id":"1"}""")
    }

    @Test
    fun `should handle the request as normal when the activation check fails`() {
        val response = MockHttpServletResponse()

        filter(active = { error("database down") }).doFilter(jsonRequest(), response, handler())

        assertThat(response.status).isEqualTo(201)
        assertThat(queued).isEmpty()
    }

    @Test
    fun `should handle the request as normal when before throws an Error`() {
        contract.beforeError = StackOverflowError()
        val response = MockHttpServletResponse()

        filter.doFilter(jsonRequest(), response, handler())
        queued.removeFirst().run()

        assertThat(response.status).isEqualTo(201)
        assertThat(contract.exchange!!.partial).isTrue()
    }

    @Test
    fun `should handle the request as normal when the executor rejects the event`() {
        val response = MockHttpServletResponse()

        filter(executor = { throw RejectedExecutionException("full") }).doFilter(jsonRequest(), response, handler())

        assertThat(response.status).isEqualTo(201)
    }

    @Test
    fun `should not fail the request when render throws an Error on the request thread`() {
        contract.renderError = StackOverflowError()
        val response = MockHttpServletResponse()

        // As with the queue full: the request thread renders the event itself.
        filter(executor = { it.run() }).doFilter(jsonRequest(), response, handler())

        assertThat(response.status).isEqualTo(201)
        verify(publisher, never()).publish(any(), any(), any())
    }

    @Test
    fun `should keep the exception the request ended with when the audit fails too`() {
        val failure = IOException("handler failed")

        assertThatThrownBy {
            filter(executor = { throw RejectedExecutionException("full") })
                .doFilter(jsonRequest(), MockHttpServletResponse()) { _, _ -> throw failure }
        }.isSameAs(failure)
    }

    @Test
    fun `should not read the before-state of an anonymous request`() {
        filter.doFilter(jsonRequest(), MockHttpServletResponse(), handler(authentication = null))
        queued.removeFirst().run()

        assertThat(contract.beforeCalls).isZero()
        assertThat(contract.fromBefore).isNull()
        assertThat(contract.exchange!!.partial).isFalse()
    }

    @Test
    fun `should mark the event partial when an authenticated request skipped the before-state`() {
        // A security chain without BeforeStateFilter.
        filter.doFilter(jsonRequest(), MockHttpServletResponse()) { request, _ ->
            request.setAttribute(PrincipalCaptureFilter.AUTHENTICATION_ATTRIBUTE, auditor())
        }
        queued.removeFirst().run()

        assertThat(contract.beforeCalls).isZero()
        assertThat(contract.exchange!!.partial).isTrue()
    }

    @Test
    fun `should send the event of an authentication without a name`() {
        filter.doFilter(jsonRequest(), MockHttpServletResponse()) { request, _ ->
            request.setAttribute(
                PrincipalCaptureFilter.AUTHENTICATION_ATTRIBUTE,
                // Unstubbed: getName() is null, as some custom tokens return.
                mock<Authentication> { on { isAuthenticated } doReturn true },
            )
        }

        queued.removeFirst().run()

        assertThat(contract.rendered).isTrue()
        assertThat(contract.exchange!!.principal).isNull()
    }

    private fun jsonRequest() =
        MockHttpServletRequest("POST", "/api/cases").apply {
            contentType = "application/json"
            setContent("""{"name":"Jan"}""".toByteArray())
            addHeader("X-Test", "early")
            queryString = "q=early"
        }

    /** Reads the body, signs the user in and writes a JSON response, as a handler behind the security chain. */

    /**
     * The security chain as far as the audit sees it: authenticates [authentication], keeps it
     * ([PrincipalCaptureFilter]) and reads the before-state ([BeforeStateFilter]); then [handle].
     */
    private fun handler(authentication: Authentication? = auditor()) =
        FilterChain { request, response ->
            SecurityContextHolder.getContext().authentication = authentication
            try {
                PrincipalCaptureFilter().doFilter(request, response) { req, res ->
                    BeforeStateFilter().doFilter(req, res) { r, s -> handle(r, s) }
                }
            } finally {
                SecurityContextHolder.clearContext()
            }
        }

    private fun auditor() =
        UsernamePasswordAuthenticationToken.authenticated(
            "auditor@example.org",
            null,
            listOf(SimpleGrantedAuthority("ROLE_USER")),
        )

    /** Reads the body and writes a JSON response, as a handler behind the security chain. */
    private fun handle(
        request: ServletRequest,
        response: ServletResponse,
    ) {
        request.inputStream.readAllBytes()
        response as HttpServletResponse
        response.apply {
            status = 201
            setHeader("Location", "/cases/1")
            contentType = "application/json"
            writer.apply {
                write("""{"id":"1"}""")
                flush()
            }
        }
    }

    private class RecordingContract : AuditContract<String> {
        override val id = "recording"
        var exchange: AuditExchange? = null
        var event: AuditEventBuilder? = null
        var mdcTraceId: String? = null
        var securityName: String? = null
        var fromBefore: String? = null
        var rendered = false
        var failBefore = false
        var failRender = false
        var beforeError: Error? = null
        var renderError: Error? = null
        var beforeCalls = 0

        override fun before(request: AuditRequest): String {
            beforeCalls++
            beforeError?.let { throw it }
            check(!failBefore) { "before fails" }
            return "kept from ${request.path}"
        }

        override fun render(
            exchange: AuditExchange,
            before: String?,
            event: AuditEventBuilder,
        ): AuditEnvelope? {
            rendered = true
            this.exchange = exchange
            renderError?.let { throw it }
            check(!failRender) { "render fails" }
            this.exchange = exchange
            this.event = event
            mdcTraceId = MDC.get("traceId")
            securityName = SecurityContextHolder.getContext().authentication?.name
            fromBefore = before
            event["action"] = "test"
            return AuditEnvelope("auditor@example.org", setOf("ROLE_USER"))
        }
    }
}
