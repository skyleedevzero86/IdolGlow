package com.sleekydz86.idolglow.translation.infrastructure

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.mbrd.domain.MbrdDocumentId
import com.sleekydz86.idolglow.mbrd.domain.MbrdDocumentPublicationStatus
import com.sleekydz86.idolglow.mbrd.domain.MbrdEditorDocumentRepository
import com.sleekydz86.idolglow.translation.application.port.out.TranslationSourcePort
import com.sleekydz86.idolglow.translation.domain.SourceContent
import com.sleekydz86.idolglow.translation.domain.SourcePage
import com.sleekydz86.idolglow.translation.domain.TranslationContentType
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate
import org.springframework.stereotype.Component
import tools.jackson.core.type.TypeReference
import tools.jackson.databind.ObjectMapper
import java.sql.ResultSet
import java.time.LocalDate
import java.util.UUID

@Component
class TranslationSourceAdapter(
    private val jdbcTemplate: NamedParameterJdbcTemplate,
    private val documentRepository: MbrdEditorDocumentRepository,
    private val objectMapper: ObjectMapper,
    private val courseSource: ArchiveCourseTranslationSource,
) : TranslationSourcePort {
    override fun load(
        type: TranslationContentType,
        key: String,
    ): SourceContent? =
        when (type) {
            TranslationContentType.NOTICE, TranslationContentType.EVENT -> document(type, key)
            TranslationContentType.ARTICLE -> article(key)
            TranslationContentType.ARCHIVE_COURSE -> courseSource.load(key, today())
            else -> {
                val id = key.toLongOrNull() ?: return null
                val params = MapSqlParameterSource("id", id).addValue("today", today())
                jdbcTemplate.query(singleSql(type), params) { rs, _ -> map(type, rs) }.firstOrNull()
            }
        }

    private fun article(key: String): SourceContent? {
        val issueSlug = key.substringBefore('/', "")
        val articleSlug = key.substringAfter('/', "")
        if (issueSlug.isEmpty() || articleSlug.isEmpty()) return null
        val params = MapSqlParameterSource("issueSlug", issueSlug).addValue("articleSlug", articleSlug)
        return jdbcTemplate
            .query(ARTICLE_SELECT + ARTICLE_BY_SLUG, params) { rs, _ -> map(TranslationContentType.ARTICLE, rs) }
            .firstOrNull()
    }

    override fun page(
        type: TranslationContentType,
        offset: Int,
        limit: Int,
    ): SourcePage {
        val params =
            MapSqlParameterSource()
                .addValue("limit", limit)
                .addValue("offset", offset)
                .addValue("today", today())
                .addValue("published", MbrdDocumentPublicationStatus.PUBLISHED.name)
        return when (type) {
            TranslationContentType.NOTICE, TranslationContentType.EVENT -> {
                val rows = jdbcTemplate.query(DOCUMENT_PAGE_SQL, params) { rs, _ -> documentRow(type, rs) }
                SourcePage(rows.filterNotNull(), rows.size)
            }
            TranslationContentType.PRODUCT,
            TranslationContentType.ARTICLE,
            TranslationContentType.GUIDE_PLACE,
            TranslationContentType.COUPON,
            -> {
                val rows = jdbcTemplate.query(pageSql(type), params) { rs, _ -> map(type, rs) }
                SourcePage(rows, rows.size)
            }
            TranslationContentType.ARCHIVE_COURSE -> {
                val rows = courseSource.page(params)
                SourcePage(rows, rows.size)
            }
            else -> SourcePage(emptyList(), 0)
        }
    }

    private fun document(
        type: TranslationContentType,
        key: String,
    ): SourceContent? {
        val id = runCatching { UUID.fromString(key.trim()) }.getOrNull()
        val document = id?.let { documentRepository.findById(MbrdDocumentId(it)) } ?: return null
        val visible =
            document.publicationStatus == MbrdDocumentPublicationStatus.PUBLISHED &&
                hasMarker(type, document.tags)
        return SourceContent.of(
            type,
            document.id.value.toString(),
            mapOf("title" to document.title, "introduction" to document.introduction, "body" to document.markdown),
            visible,
        )
    }

    private fun documentRow(
        type: TranslationContentType,
        rs: ResultSet,
    ): SourceContent? {
        val tags = readTags(rs.getString("tags_json"))
        if (!hasMarker(type, tags)) return null
        return SourceContent.of(
            type,
            rs.getObject("id").toString(),
            mapOf(
                "title" to rs.getString("title"),
                "introduction" to rs.getString("introduction"),
                "body" to rs.getString("markdown"),
            ),
            true,
        )
    }

    private fun map(
        type: TranslationContentType,
        rs: ResultSet,
    ): SourceContent {
        val key =
            if (type == TranslationContentType.ARTICLE) {
                "${rs.getString("issue_slug")}/${rs.getString("article_slug")}"
            } else {
                rs.getLong("id").toString()
            }
        return when (type) {
            TranslationContentType.PRODUCT ->
                SourceContent.of(
                    type,
                    key,
                    mapOf(
                        "name" to rs.getString("name"),
                        "description" to rs.getString("description"),
                        "precautions" to rs.getString("precautions"),
                    ),
                    true,
                )
            TranslationContentType.ARTICLE -> {
                val issueDate = rs.getObject("issue_date", LocalDate::class.java)
                SourceContent.of(
                    type,
                    key,
                    mapOf(
                        "title" to rs.getString("title"),
                        "kicker" to rs.getString("kicker"),
                        "summary" to rs.getString("summary"),
                    ),
                    issueDate != null && !issueDate.isAfter(today()),
                )
            }
            TranslationContentType.GUIDE_PLACE ->
                SourceContent.of(
                    type,
                    key,
                    mapOf("name" to rs.getString("name")),
                    rs.getString("status") == PUBLISHED_STATUS,
                )
            TranslationContentType.COUPON ->
                SourceContent.of(
                    type,
                    key,
                    mapOf("name" to rs.getString("name"), "guideText" to rs.getString("guide_text")),
                    rs.getString("status") != DRAFT_STATUS,
                )
            TranslationContentType.GLOW_COMMUNITY_POST,
            TranslationContentType.CONTENT_COMMENT,
            TranslationContentType.PRODUCT_REVIEW,
            -> memberContent(type, key, rs)
            TranslationContentType.NOTICE, TranslationContentType.EVENT ->
                throw IllegalStateException("문서 원문은 문서 저장소에서 읽어야 합니다. type=$type")
            TranslationContentType.ARCHIVE_COURSE ->
                throw IllegalStateException("강좌 원문은 강좌 원문 읽기에서 읽어야 합니다. type=$type")
        }
    }

    private fun singleSql(type: TranslationContentType): String =
        when (type) {
            TranslationContentType.PRODUCT -> "SELECT id, name, description, precautions FROM products WHERE id = :id"
            TranslationContentType.ARTICLE -> ARTICLE_SELECT + ARTICLE_BY_SLUG
            TranslationContentType.GUIDE_PLACE -> "SELECT id, name, status FROM archive_guide_places WHERE id = :id"
            TranslationContentType.COUPON -> "SELECT id, name, guide_text, status FROM coupons WHERE id = :id"
            TranslationContentType.GLOW_COMMUNITY_POST ->
                "SELECT c.id, c.title, c.content_markdown, c.blinded, c.deleted_at, $AUTHOR_STATUS " +
                    "FROM glow_community_posts c WHERE c.id = :id"
            TranslationContentType.CONTENT_COMMENT ->
                "SELECT c.id, c.content_markdown, c.blinded, c.deleted_at, $AUTHOR_STATUS " +
                    "FROM content_comments c WHERE c.id = :id"
            TranslationContentType.PRODUCT_REVIEW ->
                "SELECT c.id, c.content, c.hidden_at, $AUTHOR_STATUS FROM product_reviews c WHERE c.id = :id"
            TranslationContentType.NOTICE, TranslationContentType.EVENT ->
                throw IllegalStateException("문서 원문은 문서 저장소에서 읽어야 합니다. type=$type")
            TranslationContentType.ARCHIVE_COURSE ->
                throw IllegalStateException("강좌 원문은 강좌 원문 읽기에서 읽어야 합니다. type=$type")
        }

    private fun pageSql(type: TranslationContentType): String =
        when (type) {
            TranslationContentType.PRODUCT ->
                "SELECT id, name, description, precautions FROM products ORDER BY id LIMIT :limit OFFSET :offset"
            TranslationContentType.ARTICLE ->
                ARTICLE_SELECT + " WHERE i.issue_date <= :today ORDER BY a.id LIMIT :limit OFFSET :offset"
            TranslationContentType.GUIDE_PLACE ->
                "SELECT id, name, status FROM archive_guide_places " +
                    "WHERE status = '$PUBLISHED_STATUS' ORDER BY id LIMIT :limit OFFSET :offset"
            TranslationContentType.COUPON ->
                "SELECT id, name, guide_text, status FROM coupons " +
                    "WHERE status <> '$DRAFT_STATUS' ORDER BY id LIMIT :limit OFFSET :offset"
            else -> throw IllegalStateException("미리 번역하지 않는 콘텐츠입니다. type=$type")
        }

    private fun hasMarker(
        type: TranslationContentType,
        tags: List<String>,
    ): Boolean {
        val notice = tags.any { it.trim().equals(NOTICE_MARKER, ignoreCase = true) }
        return if (type == TranslationContentType.NOTICE) notice else !notice
    }

    private fun readTags(raw: String?): List<String> =
        raw?.let { runCatching { objectMapper.readValue(it, TAGS_TYPE) }.getOrNull() }.orEmpty()

    private fun today(): LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    companion object {
        private const val NOTICE_MARKER = "notice-board"
        private const val PUBLISHED_STATUS = "PUBLISHED"
        private const val DRAFT_STATUS = "DRAFT"
        private const val AUTHOR_STATUS =
            "(SELECT u.account_status FROM users u WHERE u.id = c.user_id) AS author_status"
        private val TAGS_TYPE = object : TypeReference<List<String>>() {}
        private const val ARTICLE_SELECT =
            "SELECT a.id, i.slug AS issue_slug, a.slug AS article_slug, a.title, a.kicker, a.summary, i.issue_date " +
                "FROM idolglow_articles a " +
                "JOIN idolglow_issues i ON i.id = a.issue_id"
        private const val ARTICLE_BY_SLUG = " WHERE i.slug = :issueSlug AND a.slug = :articleSlug"
        private const val DOCUMENT_PAGE_SQL =
            "SELECT id, title, introduction, markdown, tags_json FROM editor_documents " +
                "WHERE publication_status = :published ORDER BY updated_at DESC, id LIMIT :limit OFFSET :offset"
    }
}

private const val WITHDRAWN_STATUS = "WITHDRAWN"

private fun ResultSet.openToPublic(): Boolean =
    !getBoolean("blinded") &&
        getTimestamp("deleted_at") == null &&
        getString("author_status") != WITHDRAWN_STATUS

private fun memberContent(
    type: TranslationContentType,
    key: String,
    rs: ResultSet,
): SourceContent =
    when (type) {
        TranslationContentType.GLOW_COMMUNITY_POST ->
            SourceContent.of(
                type,
                key,
                mapOf("title" to rs.getString("title"), "content" to rs.getString("content_markdown")),
                rs.openToPublic(),
            )
        TranslationContentType.PRODUCT_REVIEW ->
            SourceContent.of(
                type,
                key,
                mapOf("content" to rs.getString("content")),
                rs.getTimestamp("hidden_at") == null && rs.getString("author_status") != WITHDRAWN_STATUS,
            )
        else -> SourceContent.of(type, key, mapOf("content" to rs.getString("content_markdown")), rs.openToPublic())
    }
