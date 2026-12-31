package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveGuidePlaceResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlace
import org.springframework.stereotype.Component
import tools.jackson.core.JacksonException
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@Component
class ArchivePlaceContentCodec(
    private val objectMapper: ObjectMapper,
) {
    fun encode(place: ArchiveGuidePlace): String =
        objectMapper.writeValueAsString(ArchiveGuidePlaceResponse.from(place))

    fun decode(content: String?): ArchiveGuidePlaceResponse? {
        if (content.isNullOrBlank()) return null
        return try {
            val complete = isComplete(objectMapper.readTree(content))
            if (complete) objectMapper.readValue(content, ArchiveGuidePlaceResponse::class.java) else null
        } catch (_: JacksonException) {
            null
        }
    }

    private fun isComplete(node: JsonNode): Boolean =
        node.isObject &&
            NUMBERS.all { node.path(it).isIntegralNumber } &&
            TEXTS.all { node.path(it).isString && node.path(it).asString().isNotBlank() } &&
            LISTS.all { isTextList(node.path(it)) } &&
            OPTIONAL_TEXTS.all { node.has(it) && (node.path(it).isNull || node.path(it).isString) } &&
            POSITIONS.all { node.has(it) && (node.path(it).isNull || node.path(it).isNumber) } &&
            node.path("latitude").isNull == node.path("longitude").isNull

    private fun isTextList(node: JsonNode): Boolean = node.isArray && node.all { it.isString }

    companion object {
        private val NUMBERS = listOf("id", "price", "displayOrder", "version")
        private val TEXTS = listOf("kind", "code", "name", "contentStatus")
        private val LISTS = listOf("imageUrls", "tags")
        private val OPTIONAL_TEXTS = listOf("parentCode", "category")
        private val POSITIONS = listOf("latitude", "longitude")
    }
}
