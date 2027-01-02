package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.EventSearchProperties
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

internal class ElasticsearchEventSearchClient(
    webClient: WebClient,
    private val objectMapper: ObjectMapper,
    private val properties: EventSearchProperties,
) {
    private val indexReady = AtomicBoolean(false)
    private val searchClient: WebClient =
        webClient.mutate().codecs { it.defaultCodecs().maxInMemorySize(MAX_RESPONSE_BYTES) }.build()

    fun search(body: Map<String, Any>): EventSearchResponse {
        ensureIndex(recheck = false)
        val first = send(HttpMethod.POST, "/${properties.index}/_search", body)
        return if (first.status == NOT_FOUND) searchAfterRecreate(body) else first
    }

    private fun searchAfterRecreate(body: Map<String, Any>): EventSearchResponse {
        ensureIndex(recheck = true)
        return send(HttpMethod.POST, "/${properties.index}/_search", body)
    }

    fun sourcesOf(response: EventSearchResponse): List<JsonNode> {
        val hits = objectMapper.readTree(response.body).path("hits").path("hits")
        return (0 until hits.size()).map { hits.get(it).path("_source") }
    }

    fun ensureIndex(recheck: Boolean) {
        if (!recheck && indexReady.get()) return
        val exists = send(HttpMethod.HEAD, "/${properties.index}", null)
        if (exists.status == NOT_FOUND) {
            val created = send(HttpMethod.PUT, "/${properties.index}", ElasticsearchEventSearchBodies.indexDefinition())
            val alreadyThere = created.body.contains("resource_already_exists_exception")
            if (!created.ok && !alreadyThere) throw failure("검색 색인 만들기 실패", created)
        } else if (!exists.ok) {
            throw failure("검색 색인 확인 실패", exists)
        }
        indexReady.set(true)
    }

    fun send(
        method: HttpMethod,
        path: String,
        body: Any?,
    ): EventSearchResponse {
        val request = searchClient.method(method).uri(properties.baseUrl.trimEnd('/') + path)
        val withBody =
            when (body) {
                null -> request
                is String -> request.contentType(MediaType.APPLICATION_NDJSON).bodyValue(body)
                else -> request.contentType(MediaType.APPLICATION_JSON).bodyValue(objectMapper.writeValueAsString(body))
            }
        return withBody
            .exchangeToMono { response ->
                response
                    .bodyToMono(String::class.java)
                    .defaultIfEmpty("")
                    .map { EventSearchResponse(response.statusCode().value(), it) }
            }.timeout(Duration.ofSeconds(properties.timeoutSeconds))
            .onErrorMap(WebClientRequestException::class.java) { IllegalStateException("검색 엔진 연결 실패. path=$path", it) }
            .onErrorMap(TimeoutException::class.java) { IllegalStateException("검색 엔진 응답 시간 초과. path=$path", it) }
            .block() ?: throw IllegalStateException("검색 엔진 응답이 비어 있습니다. path=$path")
    }

    fun failure(
        message: String,
        response: EventSearchResponse,
    ): IllegalStateException {
        val preview = response.body.take(BODY_PREVIEW)
        return IllegalStateException("$message. status=${response.status} body=$preview")
    }

    companion object {
        private const val NOT_FOUND: Int = 404
        private const val BODY_PREVIEW: Int = 300
        private const val MAX_RESPONSE_BYTES: Int = 8 * 1024 * 1024
    }
}

internal data class EventSearchResponse(
    val status: Int,
    val body: String,
) {
    val ok: Boolean get() = status in SUCCESS_RANGE

    companion object {
        val SUCCESS_RANGE: IntRange = 200..299
    }
}
