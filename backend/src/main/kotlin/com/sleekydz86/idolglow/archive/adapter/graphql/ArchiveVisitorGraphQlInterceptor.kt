package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.global.support.ClientIp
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
        val cookie = VisitorId.normalizeOrNull(request.cookies.getFirst(VisitorId.COOKIE_NAME)?.value).orEmpty()
        val address = request.remoteAddress?.address?.hostAddress ?: ClientIp.UNKNOWN
        request.configureExecutionInput { _, builder ->
            builder.graphQLContext(mapOf(VISITOR_COOKIE to cookie, VISITOR_ADDRESS to address)).build()
        }
        return chain.next(request)
    }

    companion object {
        const val VISITOR_COOKIE = "archiveVisitorCookie"
        const val VISITOR_ADDRESS = "archiveVisitorAddress"
    }
}
