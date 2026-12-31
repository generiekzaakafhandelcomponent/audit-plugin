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

import com.ritense.valtimoplugins.audit.contract.AuditContract
import com.ritense.valtimoplugins.audit.contract.AuditEnvelope
import com.ritense.valtimoplugins.audit.contract.AuditEventBuilder
import com.ritense.valtimoplugins.audit.contract.AuditExchange
import com.ritense.valtimoplugins.audit.contract.AuditRequest
import com.ritense.valtimoplugins.audit.contract.AuditResponse
import com.ritense.valtimoplugins.audit.contract.CapturedPrincipal
import io.github.oshai.kotlinlogging.KotlinLogging
import jakarta.servlet.FilterChain
import jakarta.servlet.RequestDispatcher
import jakarta.servlet.http.HttpServletRequest
import jakarta.servlet.http.HttpServletResponse
import org.slf4j.MDC
import org.springframework.http.HttpMethod
import org.springframework.security.core.Authentication
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.web.WebAttributes
import org.springframework.web.filter.OncePerRequestFilter
import org.springframework.web.servlet.DispatcherServlet
import tools.jackson.databind.ObjectMapper
import java.util.concurrent.Executor

/**
 * Sits in front of the security chain and sends one audit event per selected request, after the
 * response is final. Fail-open: never changes the response. Does nothing without an active
 * configuration.
 *
 * Copies the JSON bodies and hands the request to the active [AuditContract]:
 * [AuditContract.before] runs in [BeforeStateFilter], inside the security chain, once the user is
 * authenticated; once the response is final, the request thread copies what the contract may read into an
 * [AuditExchange], and [executor] runs [AuditContract.render] with the before-state, and the outbox write.
 * The request does not wait for those.
 */
class RequestEventFilter(
    private val active: () -> Boolean,
    private val routeResolver: RouteResolver,
    private val objectMapper: ObjectMapper,
    contract: Lazy<AuditContract<*>>,
    publisher: Lazy<AuditEventPublisher>,
    private val executor: Executor,
    metrics: Lazy<AuditMetrics> = lazyOf(NoAuditMetrics),
) : OncePerRequestFilter() {
    // Lazy: filters are created before the outbox, transaction and repository beans.
    private val contract by contract
    private val publisher by publisher
    private val metrics by metrics
    private val selector by lazy { this.contract.let { RequestSelector(it.includePatterns, it.excludePatterns) } }

    // Selection first: requests that are never audited don't trigger a configuration reload.
    override fun shouldNotFilter(request: HttpServletRequest): Boolean =
        failOpen("select") {
            request.method == HttpMethod.OPTIONS.name() ||
                !selector.isSelected(request.method.orEmpty(), RouteResolver.pathWithinApplication(request)) ||
                !active()
        } ?: true

    /**
     * Fail-open: whatever the audit code throws, the request is handled as without this filter. Only the
     * chain's own exception leaves this method.
     */
    override fun doFilterInternal(
        request: HttpServletRequest,
        response: HttpServletResponse,
        chain: FilterChain,
    ) {
        if (failOpen("check activation of") { active() } != true) return chain.doFilter(request, response)
        // Never throws: on a read error it replays what it read, then that error, as the request itself would.
        val wrappedRequest = BodyCopyingRequestWrapper.wrap(request, REQUEST_BODY_CAP)
        val started =
            failOpen("prepare the audit of") { start(wrappedRequest, response) }
                ?: return chain.doFilter(wrappedRequest, response)
        var failure: Throwable? = null
        try {
            chain.doFilter(wrappedRequest, started.response)
        } catch (e: Throwable) {
            failure = e
            throw e
        } finally {
            // Guarded: must neither fail a handled request nor replace the exception it ended with.
            failOpen("finish the audit of") { finish(request, started, failure) }
        }
    }

    /**
     * Before the request is handled: copy the request. The contract's before-state is left to
     * [BeforeStateFilter], which reads it once the user is authenticated: never for an anonymous caller.
     */
    private fun start(
        request: HttpServletRequest,
        response: HttpServletResponse,
    ): Started {
        val context = RequestContext()
        val contract = contract
        val auditRequest = AuditRequest.of(request, (request as? BodyCopyingRequestWrapper)?.body)
        val before = PendingBefore { contract.before(auditRequest) }
        val wrappedResponse = TeeResponseWrapper(response, RESPONSE_BODY_CAP)
        request.setAttribute(REQUEST_ID_ATTRIBUTE, context.requestId)
        request.setAttribute(PendingBefore.ATTRIBUTE, before)
        return Started(context, auditRequest, wrappedResponse, before)
    }

    private fun finish(
        request: HttpServletRequest,
        started: Started,
        failure: Throwable?,
    ) {
        // On the request thread: an async request completes on another one, with another MDC.
        val mdc = MDC.getCopyOfContextMap().orEmpty()
        val emission =
            Emission(
                started.context,
                request,
                started.request,
                started.response,
                started.before,
                mdc,
            )
        if (request.isAsyncStarted) {
            request.asyncContext.addListener(AsyncCompletion(emission, ::complete))
        } else {
            complete(emission, failure)
        }
    }

    /**
     * On the thread that completes the request, while the servlet objects are valid: copy, then hand off.
     * Never throws: also runs from the container's async listener.
     */
    private fun complete(
        emission: Emission,
        failure: Throwable?,
    ) {
        val exchange =
            try {
                capture(emission, failure)
            } catch (e: Throwable) {
                if (isFatal(e)) throw e
                sendFailed(emission.context.requestId, e)
                return
            }
        try {
            // Not the whole emission: it holds the response wrapper and so a second copy of the body.
            val before = emission.before.value
            executor.execute { emit(before, exchange) }
        } catch (e: Throwable) {
            if (isFatal(e)) throw e
            sendFailed(exchange.requestId, e)
        }
    }

    private fun capture(
        emission: Emission,
        failure: Throwable?,
    ): AuditExchange {
        val http = emission.http
        val authentication = http.getAttribute(PrincipalCaptureFilter.AUTHENTICATION_ATTRIBUTE) as? Authentication
        return AuditExchange(
            request = emission.request,
            response = AuditResponse.of(emission.response, emission.response.body()),
            failure = failure,
            handledException = handledException(http),
            authentication = authentication,
            principal = CapturedPrincipal.of(authentication, objectMapper),
            mdc = emission.mdc,
            route = routeResolver.resolve(http),
            requestId = emission.context.requestId,
            start = emission.context.start,
            beforeFailures = beforeFailures(emission.before, authentication),
        )
    }

    /**
     * `before` failed when it threw, and also when an authenticated request never reached [BeforeStateFilter]
     * (a security chain without it): its state is then unknown, not absent.
     */
    private fun beforeFailures(
        before: PendingBefore,
        authentication: Authentication?,
    ): List<String> =
        if (before.failed || (!before.read && BeforeStateFilter.isAuthenticated(authentication))) {
            listOf(BEFORE)
        } else {
            emptyList()
        }

    /**
     * On an audit thread (or the request thread when the queue is full): render and send. Runs with the
     * request's MDC and authentication, as render did on the request thread; restores both afterwards.
     */
    private fun emit(
        before: Any?,
        exchange: AuditExchange,
    ) {
        val previousMdc = MDC.getCopyOfContextMap()
        val previousSecurityContext = SecurityContextHolder.getContext()
        try {
            MDC.setContextMap(exchange.mdc)
            SecurityContextHolder.setContext(
                SecurityContextHolder.createEmptyContext().apply { authentication = exchange.authentication },
            )
            val event = AuditEventBuilder()
            val envelope = render(contract, exchange, before, event) ?: return
            publisher.publish(exchange.requestId, envelope, event)
        } catch (e: Throwable) {
            // Also Errors such as a StackOverflowError: with the queue full this runs on the request thread.
            if (isFatal(e)) throw e
            sendFailed(exchange.requestId, e)
        } finally {
            countFailures(exchange)
            SecurityContextHolder.setContext(previousSecurityContext)
            if (previousMdc == null) MDC.clear() else MDC.setContextMap(previousMdc)
        }
    }

    // The before-state came from this contract's own before(): its type is the contract's B.
    @Suppress("UNCHECKED_CAST")
    private fun <B : Any> render(
        contract: AuditContract<B>,
        exchange: AuditExchange,
        before: Any?,
        event: AuditEventBuilder,
    ): AuditEnvelope? = contract.render(exchange, before as B?, event)

    private fun countFailures(exchange: AuditExchange) {
        try {
            exchange.failures.forEach(metrics::enrichmentFailed)
        } catch (e: Exception) {
            log.warn(e) { "Audit metrics failed" }
        }
    }

    private fun sendFailed(
        requestId: String,
        e: Throwable,
    ) {
        log.error(e) { "Failed to send audit event $requestId" }
        try {
            metrics.sendFailed()
        } catch (metricsException: Exception) {
            log.warn(metricsException) { "Audit metrics failed" }
        }
    }

    private fun handledException(http: HttpServletRequest): Throwable? =
        http.getAttribute(DispatcherServlet.EXCEPTION_ATTRIBUTE) as? Throwable
            ?: http.getAttribute(RequestDispatcher.ERROR_EXCEPTION) as? Throwable
            ?: http.getAttribute(WebAttributes.ACCESS_DENIED_403) as? Throwable

    private fun logFailure(
        message: String,
        e: Throwable,
    ) {
        log.warn { "$message: ${e.javaClass.simpleName}" }
        log.debug(e) { message }
    }

    /** Runs audit code on the request path; on a failure logs it and returns null, so the request goes on. */
    private inline fun <T> failOpen(
        step: String,
        block: () -> T,
    ): T? =
        try {
            block()
        } catch (e: Throwable) {
            if (isFatal(e)) throw e
            log.error(e) { "Audit failed to $step the request; the request goes on without it" }
            null
        }

    /** The state of a request between [start] and [finish]. */
    private class Started(
        val context: RequestContext,
        val request: AuditRequest,
        val response: TeeResponseWrapper,
        val before: PendingBefore,
    )

    companion object {
        val REQUEST_ID_ATTRIBUTE: String = RequestEventFilter::class.java.name + ".requestId"
        const val REQUEST_BODY_CAP = 64 * 1024
        const val RESPONSE_BODY_CAP = 2 * 1024 * 1024
        private const val BEFORE = "before"

        // Not `logger`: that name is taken by the inherited GenericFilterBean field.
        private val log = KotlinLogging.logger {}
    }
}
