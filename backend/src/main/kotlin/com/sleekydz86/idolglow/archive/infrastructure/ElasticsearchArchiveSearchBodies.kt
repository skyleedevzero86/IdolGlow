package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveChangeSnapshot
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import tools.jackson.databind.JsonNode

object ElasticsearchArchiveSearchBodies {
    private const val NGRAM: String = "idolglow_archive_ngram"
    private const val NGRAM_MIN: Int = 2
    private const val NGRAM_MAX: Int = 3
    private val SEARCH_FIELDS: List<String> =
        listOf(
            "title^3",
            "title.ngram^2",
            "summary",
            "summary.ngram",
            "tags^2",
            "tags.ngram",
            "i18n.*.title^2",
            "i18n.*.title.ngram",
            "i18n.*.summary",
            "i18n.*.summary.ngram",
        )

    fun source(document: ArchiveSearchDocument): Map<String, Any?> =
        mapOf(
            "targetType" to document.targetType.name,
            "targetId" to document.targetId,
            "deleted" to document.deleted,
            "title" to document.snapshot?.title,
            "summary" to document.snapshot?.summary,
            "tags" to document.snapshot?.tags.orEmpty(),
            "group" to document.snapshot?.group,
            "subMenu" to document.snapshot?.subMenu,
            "membersOnly" to (document.snapshot?.membersOnly ?: false),
            "version" to document.version,
            "i18n" to
                document.translations.mapValues { (_, text) ->
                    mapOf("title" to text.title, "summary" to text.summary)
                },
            "translationHash" to document.translationHash,
        )

    fun addedMappings(): Map<String, Any> = mapOf("properties" to addedProperties())

    private fun addedProperties(): Map<String, Any> =
        mapOf(
            "translationHash" to keyword(),
            "i18n" to
                mapOf(
                    "properties" to
                        ArchiveSearchTranslation.LOCALES.associateWith {
                            mapOf("properties" to mapOf("title" to textWithNgram(), "summary" to textWithNgram()))
                        },
                ),
        )

    fun hit(source: JsonNode): ArchiveSearchHit =
        ArchiveSearchHit(
            targetType = ArchiveTargetType.valueOf(source.path("targetType").asString()),
            targetId = source.path("targetId").asLong(),
            snapshot =
                ArchiveChangeSnapshot(
                    title = source.path("title").asString(),
                    summary = source.path("summary").textOrNull(),
                    tags = source.path("tags").values().map { it.asString() },
                    group = source.path("group").asString(),
                    subMenu = source.path("subMenu").textOrNull(),
                    membersOnly = source.path("membersOnly").asBoolean(),
                ),
        )

    fun search(
        query: String,
        size: Int,
        filter: ArchiveArticleFilter,
        targetType: ArchiveTargetType?,
    ): Map<String, Any> {
        val match = mapOf("multi_match" to mapOf("query" to query, "fields" to SEARCH_FIELDS))
        val terms =
            listOfNotNull(
                mapOf("deleted" to false),
                filter.group?.let { mapOf("group" to it.code) },
                filter.subMenu?.let { mapOf("subMenu" to it.code) },
                targetType?.let { mapOf("targetType" to it.name) },
            )
        val bool = mapOf("must" to listOf(match), "filter" to terms.map { mapOf("term" to it) })
        val sort = listOf("_score", mapOf("targetType" to "asc"), mapOf("targetId" to "asc"))
        return mapOf("size" to size, "query" to mapOf("bool" to bool), "sort" to sort)
    }

    fun indexDefinition(): Map<String, Any> = mapOf("settings" to settings(), "mappings" to mappings())

    private fun settings(): Map<String, Any> {
        val tokenizer =
            mapOf(
                "type" to "ngram",
                "min_gram" to NGRAM_MIN,
                "max_gram" to NGRAM_MAX,
                "token_chars" to listOf("letter", "digit"),
            )
        val analyzer = mapOf("tokenizer" to NGRAM, "filter" to listOf("lowercase"))
        val analysis = mapOf("tokenizer" to mapOf(NGRAM to tokenizer), "analyzer" to mapOf(NGRAM to analyzer))
        return mapOf("analysis" to analysis)
    }

    private fun mappings(): Map<String, Any> =
        mapOf(
            "properties" to
                addedProperties() +
                mapOf(
                    "targetType" to keyword(),
                    "targetId" to mapOf("type" to "long"),
                    "deleted" to mapOf("type" to "boolean"),
                    "title" to textWithNgram(),
                    "summary" to textWithNgram(),
                    "tags" to textWithNgram(),
                    "group" to keyword(),
                    "subMenu" to keyword(),
                    "membersOnly" to mapOf("type" to "boolean"),
                    "version" to mapOf("type" to "long"),
                ),
        )

    private fun keyword(): Map<String, Any> = mapOf("type" to "keyword")

    private fun textWithNgram(): Map<String, Any> =
        mapOf("type" to "text", "fields" to mapOf("ngram" to mapOf("type" to "text", "analyzer" to NGRAM)))

    private fun JsonNode.textOrNull(): String? = if (isNull || isMissingNode) null else asString()
}
