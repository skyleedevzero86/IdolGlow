package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolFixtures
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowAdminUseCase
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowArchiveClassificationService
import com.sleekydz86.idolglow.idolglowissue.application.dto.ArchiveClassificationCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleSectionCommand
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticle
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleDraft
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleSectionDraft
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssue
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowIssueRepository
import com.sleekydz86.idolglow.idolglowissue.domain.IssueCategory
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

@DisplayName("아카이브 변경 기록의 되돌림과 호 삭제 (Postgres)")
class ArchiveOutboxRollbackPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var classificationService: IdolGlowArchiveClassificationService

    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    @Autowired private lateinit var archiveSchoolAdminService: ArchiveSchoolAdminService

    @Autowired private lateinit var idolglowIssueRepository: IdolGlowIssueRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val token = "rb" + UUID.randomUUID().toString().take(8)

    private val issueSlug = "vol-${VOLUME_BASE + Random.nextInt(VOLUME_RANGE)}-$token"

    private lateinit var articleIds: List<Long>

    @BeforeEach
    fun setUp() {
        clean()
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        articleIds = seedArticles()
        classificationService.classify(issueSlug, FIRST.slug(), NEWS)
        classificationService.classify(issueSlug, SECOND.slug(), NEWS)
    }

    @AfterEach
    fun tearDown() {
        transactionTemplate.executeWithoutResult {
            idolglowIssueRepository.findBySlug(issueSlug)?.let(idolglowIssueRepository::delete)
        }
        clean()
        SecurityContextHolder.clearContext()
    }

    @DisplayName("T1 아카이브 글 2개와 일반 글 1개가 있는 호를 지우면 아카이브 글 2개만 삭제로 남는다")
    @Test
    fun deletingIssueRecordsOnlyArchivedArticles() {
        // given
        val archived = articleIds.take(ARCHIVED_COUNT)
        val plain = articleIds.last()

        // when
        idolGlowAdminUseCase.deleteIssue(issueSlug)

        // then
        assertEquals(listOf(CREATED_THEN_DELETED, CREATED_THEN_DELETED), archived.map(::changesOf))
        assertEquals(emptyList<Pair<String, Long>>(), changesOf(plain))
        assertEquals(0, count("select count(*) from idolglow_articles where slug like ?", "$token%"))
    }

    @DisplayName("T2 아카이브 글 수정이 되돌려지면 제목과 버전과 변경 기록이 그대로다")
    @Test
    fun rollsBackArticleUpdate() {
        // given
        val command = articleCommand("$token 새 제목")

        // when
        failAfter { idolGlowAdminUseCase.updateArticle(issueSlug, FIRST.slug(), command) }

        // then
        assertEquals("$token 제목", text("select title from idolglow_articles where id = ?", articleIds.first()))
        assertEquals(1, count("select archive_version from idolglow_articles where id = ?", articleIds.first()))
        assertEquals(ARCHIVED_COUNT, outboxCount())
    }

    @DisplayName("T3 아카이브 글 삭제가 되돌려지면 글과 변경 기록이 그대로다")
    @Test
    fun rollsBackArticleDelete() {
        // given
        val slug = FIRST.slug()

        // when
        failAfter { idolGlowAdminUseCase.deleteArticle(issueSlug, slug) }

        // then
        assertEquals(1, count("select count(*) from idolglow_articles where id = ?", articleIds.first()))
        assertEquals(1, count("select archive_version from idolglow_articles where id = ?", articleIds.first()))
        assertEquals(ARCHIVED_COUNT, outboxCount())
    }

    @DisplayName("T4 호 삭제가 되돌려지면 호와 글과 변경 기록이 그대로다")
    @Test
    fun rollsBackIssueDelete() {
        // given
        val slug = issueSlug

        // when
        failAfter { idolGlowAdminUseCase.deleteIssue(slug) }

        // then
        assertEquals(1, count("select count(*) from idolglow_issues where slug = ?", slug))
        assertEquals(articleIds.size, count("select count(*) from idolglow_articles where slug like ?", "$token%"))
        assertEquals(ARCHIVED_COUNT, outboxCount())
    }

    @DisplayName("T5 학교 수정이 되돌려지면 이름과 버전과 변경 기록이 그대로다")
    @Test
    fun rollsBackSchoolUpdate() {
        // given
        val input = ArchiveSchoolFixtures.input()
        val schoolId = archiveSchoolAdminService.createSchool(input).id

        // when
        failAfter { archiveSchoolAdminService.updateSchool(schoolId, input.copy(name = "새빛예술학교")) }

        // then
        assertEquals(input.name, text("select name from archive_schools where id = ?", schoolId))
        assertEquals(1, count("select version from archive_schools where id = ?", schoolId))
        assertEquals(ARCHIVED_COUNT + 1, outboxCount())
    }

    @DisplayName("T6 학교 삭제가 되돌려지면 학교와 변경 기록이 그대로다")
    @Test
    fun rollsBackSchoolDelete() {
        // given
        val schoolId = archiveSchoolAdminService.createSchool(ArchiveSchoolFixtures.input()).id

        // when
        failAfter { archiveSchoolAdminService.deleteSchool(schoolId) }

        // then
        assertEquals(1, count("select count(*) from archive_schools where id = ?", schoolId))
        assertEquals(1, count("select version from archive_schools where id = ?", schoolId))
        assertEquals(ARCHIVED_COUNT + 1, outboxCount())
    }

    private fun failAfter(change: () -> Unit) {
        assertThrows<IllegalStateException> {
            transactionTemplate.executeWithoutResult {
                change()
                error("변경 뒤 실패")
            }
        }
    }

    private fun clean() {
        jdbcTemplate.update("delete from archive_outbox")
        jdbcTemplate.update("delete from archive_school_terms")
        jdbcTemplate.update("delete from archive_schools")
    }

    private fun String.slug(): String = "$token-$this"

    private fun changesOf(articleId: Long): List<Pair<String, Long>> =
        jdbcTemplate.query(
            "select change_type, version from archive_outbox " +
                "where target_type = 'ARTICLE' and target_id = ? order by id",
            { rs, _ -> rs.getString("change_type") to rs.getLong("version") },
            articleId,
        )

    private fun outboxCount(): Int = count("select count(*) from archive_outbox")

    private fun count(
        sql: String,
        vararg args: Any,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, *args)!!

    private fun text(
        sql: String,
        vararg args: Any,
    ): String = jdbcTemplate.queryForObject(sql, String::class.java, *args)!!

    private fun articleCommand(title: String): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = title,
            kicker = "부제",
            summary = "요약",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            tags = listOf("트렌드"),
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = listOf(UpsertIdolGlowArticleSectionCommand(heading = "소제목", body = "본문", note = null)),
        )

    private fun seedArticles(): List<Long> =
        transactionTemplate.execute {
            val issue =
                IdolGlowIssue.create(
                    slug = issueSlug,
                    volume = VOLUME_BASE + Random.nextInt(VOLUME_RANGE),
                    issueDate = LocalDate.of(2001, 4, 1),
                    coverImageUrl = "https://example.com/cover.jpg",
                    teaser = "$token 소개 문구",
                )
            listOf(FIRST, SECOND, PLAIN).forEach { issue.addArticle(IdolGlowArticle.create(issue, it.slug(), draft())) }
            val saved = idolglowIssueRepository.save(issue).articles.associate { it.slug to it.id }
            listOf(FIRST, SECOND, PLAIN).map { saved.getValue(it.slug()) }
        }!!

    private fun draft(): IdolGlowArticleDraft =
        IdolGlowArticleDraft(
            title = "$token 제목",
            kicker = "부제",
            summary = "요약",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            highlightQuote = null,
            sections = listOf(IdolGlowArticleSectionDraft(heading = "소제목", body = "본문", note = null)),
            galleryImageUrls = listOf("https://example.com/hero.jpg"),
            tags = listOf("트렌드"),
        )

    companion object {
        private val NEWS = ArchiveClassificationCommand("news", null, false)
        private val CREATED_THEN_DELETED = listOf("CREATED" to 1L, "DELETED" to 2L)
        private const val FIRST = "first"
        private const val SECOND = "second"
        private const val PLAIN = "plain"
        private const val ARCHIVED_COUNT = 2
        private const val VOLUME_BASE = 500_000
        private const val VOLUME_RANGE = 200_000
    }
}
