package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.ArchiveSearchProperties
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import org.springframework.http.HttpMethod
import org.springframework.http.MediaType
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import org.springframework.web.reactive.function.client.WebClientRequestException
import tools.jackson.databind.ObjectMapper
import java.time.Duration
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

@Component
class ElasticsearchArchiveSearchAdapter(
    private val webClient: WebClient,
    private val objectMapper: ObjectMapper,
    private val properties: ArchiveSearchProperties,
    private val searchMetrics: SearchMetrics,
) : ArchiveSearchIndexPort {
    private val indexReady = AtomicBoolean(false)

    override fun index(
        document: ArchiveSearchDocument,
        overwriteSameVersion: Boolean,
    ): ArchiveSearchIndexOutcome =
        runCatching { store(document, overwriteSameVersion) }
            .onSuccess { outcome ->
                searchMetrics.indexed(METRIC_INDEX, if (outcome == ArchiveSearchIndexOutcome.STALE) STALE else INDEXED)
            }
            .onFailure { searchMetrics.indexed(METRIC_INDEX, SearchMetrics.RESULT_FAILURE) }
            .getOrThrow()

    private fun store(
        document: ArchiveSearchDocument,
        overwriteSameVersion: Boolean,
    ): ArchiveSearchIndexOutcome {
        ensureIndex(recheck = true)
        val versionType = if (overwriteSameVersion) "external_gte" else "external"
        val query = "version=${document.version}&version_type=$versionType"
        val path = "/${properties.index}/_doc/${document.documentId}?$query"
        val response = send(HttpMethod.PUT, path, ElasticsearchArchiveSearchBodies.source(document))
        return when {
            response.status == CONFLICT -> ArchiveSearchIndexOutcome.STALE
            response.ok -> ArchiveSearchIndexOutcome.INDEXED
            else -> throw failure("검색 색인 저장 실패. documentId=${document.documentId}", response)
        }
    }

    override fun search(
        query: String,
        size: Int,
        filter: ArchiveArticleFilter,
        targetType: ArchiveTargetType?,
    ): List<ArchiveSearchHit> {
        ensureIndex(recheck = false)
        val body = ElasticsearchArchiveSearchBodies.search(query, size, filter, targetType)
        val first = send(HttpMethod.POST, "/${properties.index}/_search", body)
        val response = if (first.status == NOT_FOUND) searchAfterRecreate(body) else first
        if (!response.ok) throw failure("아카이브 검색 실패", response)
        val hits = objectMapper.readTree(response.body).path("hits").path("hits")
        return (0 until hits.size()).map { ElasticsearchArchiveSearchBodies.hit(hits.get(it).path("_source")) }
    }

    override fun scan(): List<ArchiveIndexedEntry> {
        ensureIndex(recheck = true)
        refresh()
        val entries = mutableListOf<ArchiveIndexedEntry>()
        var after: List<Any>? = null
        do {
            val body = ElasticsearchArchiveSearchScan.page(after)
            val response = send(HttpMethod.POST, "/${properties.index}/_search", body)
            if (!response.ok) throw failure("검색 색인 훑기 실패", response)
            val hits = objectMapper.readTree(response.body).path("hits").path("hits")
            for (position in 0 until hits.size()) {
                entries += ElasticsearchArchiveSearchScan.entry(hits.get(position).path("_source"))
            }
            after = entries.lastOrNull()?.let { listOf(it.targetType.name, it.targetId) }
        } while (hits.size() > 0)
        return entries
    }

    fun refresh() {
        val response = send(HttpMethod.POST, "/${properties.index}/_refresh", null)
        if (!response.ok) throw failure("검색 색인 새로 고침 실패", response)
    }

    private fun searchAfterRecreate(body: Map<String, Any>): SearchResponse {
        ensureIndex(recheck = true)
        return send(HttpMethod.POST, "/${properties.index}/_search", body)
    }

    private fun ensureIndex(recheck: Boolean) {
        if (!recheck && indexReady.get()) return
        val exists = send(HttpMethod.HEAD, "/${properties.index}", null)
        when {
            exists.status == NOT_FOUND -> createIndex()
            !exists.ok -> throw failure("검색 색인 확인 실패", exists)
            !indexReady.get() -> addTranslationFields()
        }
        indexReady.set(true)
    }

    private fun createIndex() {
        val created = send(HttpMethod.PUT, "/${properties.index}", ElasticsearchArchiveSearchBodies.indexDefinition())
        val alreadyThere = created.body.contains("resource_already_exists_exception")
        if (!created.ok && !alreadyThere) throw failure("검색 색인 만들기 실패", created)
    }

    private fun addTranslationFields() {
        val body = ElasticsearchArchiveSearchBodies.addedMappings()
        val added = send(HttpMethod.PUT, "/${properties.index}/_mapping", body)
        if (!added.ok) throw failure("검색 색인 다국어 필드 추가 실패", added)
    }

    private fun send(
        method: HttpMethod,
        path: String,
        body: Any?,
    ): SearchResponse {
        val request = webClient.method(method).uri(properties.baseUrl.trimEnd('/') + path)
        val withBody =
            if (body == null) {
                request
            } else {
                request.contentType(MediaType.APPLICATION_JSON).bodyValue(objectMapper.writeValueAsString(body))
            }
        return withBody
            .exchangeToMono { response ->
                response
                    .bodyToMono(String::class.java)
                    .defaultIfEmpty("")
                    .map { SearchResponse(response.statusCode().value(), it) }
            }.timeout(Duration.ofSeconds(properties.timeoutSeconds))
            .onErrorMap(WebClientRequestException::class.java) { IllegalStateException("검색 엔진 연결 실패. path=$path", it) }
            .onErrorMap(TimeoutException::class.java) { IllegalStateException("검색 엔진 응답 시간 초과. path=$path", it) }
            .block() ?: throw IllegalStateException("검색 엔진 응답이 비어 있습니다. path=$path")
    }

    private fun failure(
        message: String,
        response: SearchResponse,
    ): IllegalStateException {
        val preview = response.body.take(BODY_PREVIEW)
        return IllegalStateException("$message. status=${response.status} body=$preview")
    }

    private data class SearchResponse(
        val status: Int,
        val body: String,
    ) {
        val ok: Boolean get() = status in SUCCESS_RANGE
    }

    companion object {
        private const val INDEXED: String = SearchMetrics.RESULT_INDEXED
        private const val STALE: String = SearchMetrics.RESULT_STALE
        private const val METRIC_INDEX: String = "archive"
        private const val CONFLICT: Int = 409
        private const val NOT_FOUND: Int = 404
        private val SUCCESS_RANGE: IntRange = 200..299
        private const val BODY_PREVIEW: Int = 300
    }
}
