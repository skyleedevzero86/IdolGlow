package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.visit.domain.VisitorId
import org.springframework.graphql.server.WebGraphQlInterceptor
import org.springframework.graphql.server.WebGraphQlRequest
import org.springframework.graphql.server.WebGraphQlResponse
import org.springframework.stereotype.Component
import reactor.core.publisher.Mono

@Component
class ArchiveVisitorGraphQlInterceptor : WebGraphQlInterceptor {
    override fun intercept(
        request: WebGraphQlRequest,
        chain: WebGraphQlInterceptor.Chain,
    ): Mono<WebGraphQlResponse> {
        val key = visitorKeyOf(request)
        request.configureExecutionInput { _, builder ->
            builder.graphQLContext(mapOf(VISITOR_KEY to key)).build()
        }
        return chain.next(request)
    }

    private fun visitorKeyOf(request: WebGraphQlRequest): String {
        val cookie = VisitorId.normalizeOrNull(request.cookies.getFirst(VisitorId.COOKIE_NAME)?.value)
        if (cookie != null) return "vid:$cookie"
        return "ip:${request.remoteAddress?.address?.hostAddress ?: UNKNOWN}"
    }

    companion object {
        const val VISITOR_KEY = "archiveVisitorKey"
        private const val UNKNOWN = "unknown"
    }
}
