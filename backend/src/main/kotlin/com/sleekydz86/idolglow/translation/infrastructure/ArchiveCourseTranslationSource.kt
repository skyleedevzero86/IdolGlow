package com.sleekydz86.idolglow.translation.infrastructure

import com.sleekydz86.idolglow.translation.domain.ArchiveCourseFields
import com.sleekydz86.idolglow.translation.domain.SourceContent
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper
import java.sql.ResultSet
import java.time.LocalDate

@Component
class ArchiveCourseTranslationSource(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
    private val objectMapper: ObjectMapper,
) {
    fun load(
        key: String,
        today: LocalDate,
    ): SourceContent? {
        val issueSlug = key.substringBefore('/', "")
        val articleSlug = key.substringAfter('/', "")
        if (issueSlug.isEmpty() || articleSlug.isEmpty()) return null
        val params =
            MapSqlParameterSource("issueSlug", issueSlug)
                .addValue("articleSlug", articleSlug)
                .addValue("today", today)
        return jdbcTemplate.query(SELECT + BY_SLUG, params) { rs, _ -> toSource(rs) }.firstOrNull()
    }

    fun page(params: MapSqlParameterSource): List<SourceContent> =
        jdbcTemplate.query(SELECT + PAGE, params) { rs, _ -> toSource(rs) }

    private fun toSource(rs: ResultSet): SourceContent {
        val fields =
            mapOf(
                ArchiveCourseFields.TIME to rs.getString("class_time"),
                ArchiveCourseFields.PLACE to rs.getString("place"),
                ArchiveCourseFields.SUPPLIES to rs.getString("supplies"),
                ArchiveCourseFields.INTRO to rs.getString("intro"),
            ) + numbered(rs.getString("weeks"), ArchiveCourseFields::week) +
                numbered(rs.getString("cautions"), ArchiveCourseFields::caution) +
                numbered(rs.getString("tips"), ArchiveCourseFields::tip) +
                faqFields(rs.getString("faqs"))
        val published = rs.getBoolean("published") && rs.getString("archive_sub_menu") == COURSE_SUB_MENU
        return SourceContent.of(
            TranslationContentType.ARCHIVE_COURSE,
            "${rs.getString("issue_slug")}/${rs.getString("article_slug")}",
            fields,
            published,
        )
    }

    private fun numbered(
        raw: String?,
        name: (Int) -> String,
    ): Map<String, String> =
        readLines(raw).mapIndexed { index, line -> name(index + 1) to line }.toMap()

    private fun faqFields(raw: String?): Map<String, String> =
        readPairs(raw)
            .flatMapIndexed { index, pair ->
                listOf(
                    ArchiveCourseFields.question(index + 1) to pair.getOrElse(0) { "" },
                    ArchiveCourseFields.answer(index + 1) to pair.getOrElse(1) { "" },
                )
            }.toMap()

    private fun readLines(raw: String?): List<String> =
        if (raw.isNullOrBlank()) emptyList() else objectMapper.readValue(raw, LINES_TYPE)

    private fun readPairs(raw: String?): List<List<String>> =
        if (raw.isNullOrBlank()) emptyList() else objectMapper.readValue(raw, PAIRS_TYPE)

    companion object {
        private const val COURSE_SUB_MENU = "GLOW_RECOMMENDED_COURSE"
        private val LINES_TYPE = object : TypeReference<List<String>>() {}
        private val PAIRS_TYPE = object : TypeReference<List<List<String>>>() {}
        private const val SELECT =
            "SELECT i.slug AS issue_slug, a.slug AS article_slug, a.archive_sub_menu, " +
                "(i.issue_date <= :today) AS published, " +
                "c.class_time, c.place, c.supplies, c.intro, c.weeks, c.cautions, c.tips, c.faqs " +
                "FROM archive_course_details c " +
                "JOIN idolglow_articles a ON a.id = c.article_id " +
                "JOIN idolglow_issues i ON i.id = a.issue_id"
        private const val BY_SLUG = " WHERE i.slug = :issueSlug AND a.slug = :articleSlug"
        private const val PAGE = " ORDER BY c.article_id LIMIT :limit OFFSET :offset"
    }
}
