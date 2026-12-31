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

import com.ritense.valtimo.contract.annotation.SkipComponentScan
import com.ritense.valtimo.contract.endpoint.EndpointDescription
import jakarta.servlet.http.HttpServletRequest
import org.springframework.beans.factory.ObjectProvider
import org.springframework.http.server.PathContainer
import org.springframework.stereotype.Component
import org.springframework.web.method.HandlerMethod
import org.springframework.web.servlet.HandlerMapping
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping
import org.springframework.web.util.pattern.PathPattern
import org.springframework.web.util.pattern.PathPatternParser

/**
 * Route of a request: the MVC pattern it was dispatched to; else the MVC pattern it would match
 * (rejected in the security chain); else the raw path.
 */
@Component
@SkipComponentScan
class RouteResolver(
    private val handlerMappings: ObjectProvider<RequestMappingHandlerMapping>,
) {
    private val routes: List<MvcRoute> by lazy { collectRoutes() }

    fun resolve(request: HttpServletRequest): ResolvedRoute {
        val handler = request.getAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE) as? HandlerMethod
        val pattern = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE)?.toString()
        if (handler != null && pattern != null) {
            @Suppress("UNCHECKED_CAST")
            val variables =
                request.getAttribute(
                    HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE,
                ) as? Map<String, String>
            return ResolvedRoute(pattern, variables.orEmpty(), label(handler))
        }
        val path = pathWithinApplication(request)
        val container = PathContainer.parsePath(path)
        // MVC serves HEAD through GET mappings.
        val method = if (request.method == "HEAD") "GET" else request.method.orEmpty()
        val match =
            routes
                .filter { it.methods.isEmpty() || method in it.methods }
                .filter { it.pattern.matches(container) }
                .minWithOrNull { a, b -> PathPattern.SPECIFICITY_COMPARATOR.compare(a.pattern, b.pattern) }
                ?: return ResolvedRoute(path, emptyMap(), null)
        val variables =
            match.pattern
                .matchAndExtract(container)
                ?.uriVariables
                .orEmpty()
        return ResolvedRoute(match.pattern.patternString, variables, match.label)
    }

    private fun collectRoutes(): List<MvcRoute> =
        handlerMappings.orderedStream().toList().flatMap { mapping ->
            mapping.handlerMethods.flatMap { (info, handler) ->
                val methods =
                    info.methodsCondition.methods
                        .map { it.name }
                        .toSet()
                val patterns =
                    info.pathPatternsCondition?.patterns
                        ?: info.patternValues.map { PathPatternParser.defaultInstance.parse(it) }
                patterns.map { MvcRoute(methods, it, label(handler)) }
            }
        }

    private fun label(handler: HandlerMethod): EndpointLabel? =
        handler.getMethodAnnotation(EndpointDescription::class.java)?.let { EndpointLabel(it.en, it.nl) }

    companion object {
        fun pathWithinApplication(request: HttpServletRequest): String =
            request.requestURI.orEmpty().removePrefix(request.contextPath.orEmpty())
    }
}
