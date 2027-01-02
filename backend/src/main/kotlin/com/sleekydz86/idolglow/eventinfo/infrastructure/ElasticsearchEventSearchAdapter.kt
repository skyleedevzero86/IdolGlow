package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.EventSearchProperties
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSearchIndexPort
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchHit
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchIndexOutcome
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import org.springframework.http.HttpMethod
import org.springframework.stereotype.Component
import org.springframework.web.reactive.function.client.WebClient
import tools.jackson.databind.ObjectMapper

@Component
class ElasticsearchEventSearchAdapter(
    webClient: WebClient,
    private val objectMapper: ObjectMapper,
    private val properties: EventSearchProperties,
    private val searchMetrics: SearchMetrics,
) : EventSearchIndexPort {
    private val client = ElasticsearchEventSearchClient(webClient, objectMapper, properties)

    override fun index(
        document: EventSearchDocument,
        overwriteSameVersion: Boolean,
    ): EventSearchIndexOutcome =
        runCatching { store(document, overwriteSameVersion) }
            .onSuccess { outcome ->
                searchMetrics.indexed(METRIC_INDEX, if (outcome == EventSearchIndexOutcome.STALE) STALE else INDEXED)
            }
            .onFailure { searchMetrics.indexed(METRIC_INDEX, SearchMetrics.RESULT_FAILURE) }
            .getOrThrow()

    private fun store(
        document: EventSearchDocument,
        overwriteSameVersion: Boolean,
    ): EventSearchIndexOutcome {
        client.ensureIndex(recheck = true)
        val query = "version=${document.metaVersion}&version_type=${versionType(overwriteSameVersion)}"
        val path = "/${properties.index}/_doc/${document.globalId}?$query"
        val response = client.send(HttpMethod.PUT, path, ElasticsearchEventSearchBodies.source(document))
        return when {
            response.status == CONFLICT -> EventSearchIndexOutcome.STALE
            response.ok -> EventSearchIndexOutcome.INDEXED
            else -> throw client.failure("검색 색인 저장 실패. globalId=${document.globalId}", response)
        }
    }

    override fun indexAll(
        documents: List<EventSearchDocument>,
        overwriteSameVersion: Boolean,
    ): List<EventSearchIndexOutcome> {
        if (documents.isEmpty()) return emptyList()
        return runCatching { storeAll(documents, versionType(overwriteSameVersion)) }
            .onSuccess { outcomes ->
                outcomes.forEach {
                    searchMetrics.indexed(METRIC_INDEX, if (it == EventSearchIndexOutcome.STALE) STALE else INDEXED)
                }
            }.onFailure { searchMetrics.indexed(METRIC_INDEX, SearchMetrics.RESULT_FAILURE) }
            .getOrThrow()
    }

    private fun storeAll(
        documents: List<EventSearchDocument>,
        versionType: String,
    ): List<EventSearchIndexOutcome> {
        client.ensureIndex(recheck = true)
        val lines = documents.joinToString("") { bulkLines(it, versionType) }
        val response = client.send(HttpMethod.POST, "/${properties.index}/_bulk?filter_path=items.index.status", lines)
        if (!response.ok) throw client.failure("검색 색인 묶음 저장 실패", response)
        val items = objectMapper.readTree(response.body).path("items")
        check(items.size() == documents.size) {
            "검색 색인 묶음 저장 결과 수가 다릅니다. sent=${documents.size} received=${items.size()}"
        }
        return documents.mapIndexed { position, document ->
            outcomeOf(document.globalId, items.get(position).path("index").path("status").asInt())
        }
    }

    private fun bulkLines(
        document: EventSearchDocument,
        versionType: String,
    ): String {
        val target =
            mapOf("_id" to document.globalId, "version" to document.metaVersion, "version_type" to versionType)
        val source = ElasticsearchEventSearchBodies.source(document)
        return listOf(mapOf("index" to target), source).joinToString("") { objectMapper.writeValueAsString(it) + "\n" }
    }

    private fun outcomeOf(
        globalId: String,
        status: Int,
    ): EventSearchIndexOutcome =
        when (status) {
            CONFLICT -> EventSearchIndexOutcome.STALE
            in EventSearchResponse.SUCCESS_RANGE -> EventSearchIndexOutcome.INDEXED
            else -> throw IllegalStateException("검색 색인 저장 실패. globalId=$globalId status=$status")
        }

    private fun versionType(overwriteSameVersion: Boolean): String =
        if (overwriteSameVersion) "external_gte" else "external"

    override fun scan(): List<EventSearchDocument> {
        client.ensureIndex(recheck = true)
        refresh()
        val documents = mutableListOf<EventSearchDocument>()
        do {
            val body = ElasticsearchEventSearchBodies.scanPage(documents.lastOrNull()?.globalId)
            val response = client.send(HttpMethod.POST, "/${properties.index}/_search", body)
            if (!response.ok) throw client.failure("검색 색인 훑기 실패", response)
            val page = client.sourcesOf(response).map(ElasticsearchEventSearchBodies::document)
            documents += page
        } while (page.isNotEmpty())
        return documents
    }

    override fun search(
        query: String,
        size: Int,
    ): List<EventSearchHit> {
        val response = client.search(ElasticsearchEventSearchBodies.search(query, size))
        if (!response.ok) throw client.failure("공연 검색 실패", response)
        return client.sourcesOf(response).map(ElasticsearchEventSearchBodies::hit)
    }

    fun refresh() {
        val response = client.send(HttpMethod.POST, "/${properties.index}/_refresh", null)
        if (!response.ok) throw client.failure("검색 색인 새로 고침 실패", response)
    }

    companion object {
        private const val INDEXED: String = SearchMetrics.RESULT_INDEXED
        private const val STALE: String = SearchMetrics.RESULT_STALE
        private const val METRIC_INDEX: String = "event"
        private const val CONFLICT: Int = 409
    }
}
