package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import tools.jackson.databind.JsonNode

object ElasticsearchArchiveSearchScan {
    private const val PAGE_SIZE: Int = 500
    private val FIELDS: List<String> = listOf("targetType", "targetId", "version", "deleted", "translationHash")

    fun page(after: List<Any>?): Map<String, Any> {
        val base =
            mapOf(
                "size" to PAGE_SIZE,
                "query" to mapOf("match_all" to emptyMap<String, Any>()),
                "_source" to FIELDS,
                "sort" to listOf(mapOf("targetType" to "asc"), mapOf("targetId" to "asc")),
            )
        return if (after == null) base else base + ("search_after" to after)
    }

    fun entry(source: JsonNode): ArchiveIndexedEntry =
        ArchiveIndexedEntry(
            targetType = ArchiveTargetType.valueOf(source.path("targetType").asString()),
            targetId = source.path("targetId").asLong(),
            version = source.path("version").asLong(),
            deleted = source.path("deleted").asBoolean(),
            translationHash = source.path("translationHash").textOrEmpty(),
        )

    private fun JsonNode.textOrEmpty(): String = if (isNull || isMissingNode) "" else asString()
}
