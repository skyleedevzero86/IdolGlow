package com.sleekydz86.idolglow.archive.infrastructure

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchTranslationPort
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchTranslation
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Component
import tools.jackson.databind.JsonNode
import tools.jackson.databind.ObjectMapper

@Component
class ArchiveSearchTranslationJdbcAdapter(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
    private val objectMapper: ObjectMapper,
) : ArchiveSearchTranslationPort {
    override fun visibleFor(
        targetType: ArchiveTargetType,
        targetIds: Collection<Long>,
    ): Map<Long, Map<String, ArchiveSearchTranslation>> {
        val sql = sqlFor(targetType)
        if (targetIds.isEmpty() || sql == null) return emptyMap()
        val params =
            MapSqlParameterSource("ids", targetIds.distinct())
                .addValue("keys", targetIds.distinct().map(Long::toString))
                .addValue("locales", ArchiveSearchTranslation.LOCALES)
        val rows =
            jdbcTemplate.query(sql, params) { rs, _ ->
                VisibleRow(rs.getString("target_key").toLong(), rs.getString("locale"), rs.getString("fields_json"))
            }
        return rows
            .mapNotNull { row ->
                translationOf(targetType, row.fieldsJson)?.let { Triple(row.targetId, row.locale, it) }
            }
            .groupBy({ it.first }, { it.second to it.third })
            .mapValues { (_, pairs) -> pairs.toMap() }
    }

    private fun sqlFor(targetType: ArchiveTargetType): String? =
        when (targetType) {
            ArchiveTargetType.ARTICLE -> ARTICLE_SQL
            ArchiveTargetType.GUIDE_PLACE -> PLACE_SQL
            ArchiveTargetType.SCHOOL -> null
        }

    private fun translationOf(
        targetType: ArchiveTargetType,
        fieldsJson: String?,
    ): ArchiveSearchTranslation? {
        if (fieldsJson.isNullOrBlank()) return null
        val fields = objectMapper.readTree(fieldsJson)
        val titleField = if (targetType == ArchiveTargetType.GUIDE_PLACE) "name" else "title"
        val title = fields.path(titleField).nonBlankText()
        val summary = fields.path("summary").nonBlankText()
        return if (title == null && summary == null) null else ArchiveSearchTranslation(title, summary)
    }

    private fun JsonNode.nonBlankText(): String? =
        if (isNull || isMissingNode) null else asString().trim().ifEmpty { null }

    private data class VisibleRow(
        val targetId: Long,
        val locale: String,
        val fieldsJson: String?,
    )

    companion object {
        private const val VISIBLE_FILTER =
            "t.status = 'VISIBLE' AND t.locale IN (:locales)"
        private const val ARTICLE_SQL =
            "SELECT CONCAT(a.id, '') AS target_key, t.locale, t.fields_json FROM idolglow_articles a " +
                "JOIN idolglow_issues i ON i.id = a.issue_id " +
                "JOIN content_translation t ON t.content_type = 'ARTICLE' " +
                "AND t.content_key = CONCAT(i.slug, '/', a.slug) " +
                "WHERE a.id IN (:ids) AND " + VISIBLE_FILTER
        private const val PLACE_SQL =
            "SELECT t.content_key AS target_key, t.locale, t.fields_json FROM content_translation t " +
                "WHERE t.content_type = 'GUIDE_PLACE' AND t.content_key IN (:keys) AND " + VISIBLE_FILTER
    }
}
