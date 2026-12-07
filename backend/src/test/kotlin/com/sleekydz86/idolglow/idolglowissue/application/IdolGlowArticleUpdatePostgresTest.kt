package com.sleekydz86.idolglow.idolglowissue.application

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
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.transaction.support.TransactionTemplate
import java.time.LocalDate
import java.util.UUID
import kotlin.random.Random

@DisplayName("관리자 기사 수정 (Postgres)")
class IdolGlowArticleUpdatePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    @Autowired private lateinit var idolglowIssueRepository: IdolGlowIssueRepository

    @Autowired private lateinit var transactionTemplate: TransactionTemplate

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private val token = "up" + UUID.randomUUID().toString().take(8)

    private val issueSlug = "vol-${VOLUME_BASE + Random.nextInt(VOLUME_RANGE)}-$token"

    private var articleId: Long = 0

    @BeforeEach
    fun setUp() {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        articleId = seedArticle()
    }

    @AfterEach
    fun tearDown() {
        transactionTemplate.executeWithoutResult {
            idolglowIssueRepository.findBySlug(issueSlug)?.let(idolglowIssueRepository::delete)
        }
        SecurityContextHolder.clearContext()
    }

    @DisplayName("본문 구역·갤러리·태그가 이미 있는 기사를 고치면 새 값으로 바뀐다")
    @Test
    fun updatesArticleThatAlreadyHasChildren() {
        // given
        val command =
            command(
                bodies = listOf("바꾼 첫 문단 😀", "새 둘째 문단 日本語", "새 셋째 문단 中文"),
                gallery = listOf("https://example.com/extra.jpg"),
                tags = listOf("맛집", "여행"),
            )

        // when
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), command)

        // then
        assertEquals(
            listOf("바꾼 첫 문단 😀", "새 둘째 문단 日本語", "새 셋째 문단 中文"),
            column("idolglow_article_sections", "body"),
        )
        assertEquals(
            listOf(HERO, CARD, "https://example.com/extra.jpg", COVER),
            column("idolglow_article_gallery_images", "image_url"),
        )
        assertEquals(listOf("맛집", "여행"), column("idolglow_article_tags", "tag_name"))
    }

    @DisplayName("본문 구역과 태그를 줄이면 빠진 줄이 지워지고 순서를 바꾼 태그는 새 순서로 남는다")
    @Test
    fun shrinksAndReordersChildren() {
        // given
        idolGlowAdminUseCase.updateArticle(
            issueSlug,
            slug(),
            command(bodies = listOf("하나", "둘", "셋"), tags = listOf("가", "나", "다")),
        )

        // when
        idolGlowAdminUseCase.updateArticle(issueSlug, slug(), command(bodies = listOf("하나만"), tags = listOf("다", "가")))

        // then
        assertEquals(listOf("하나만"), column("idolglow_article_sections", "body"))
        assertEquals(listOf("다", "가"), column("idolglow_article_tags", "tag_name"))
        assertEquals(listOf(HERO, CARD, COVER), column("idolglow_article_gallery_images", "image_url"))
    }

    private fun slug(): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, articleId)!!

    private fun column(
        table: String,
        column: String,
    ): List<String> =
        jdbcTemplate.queryForList(
            "select $column from $table where article_id = ? order by display_order",
            String::class.java,
            articleId,
        )

    private fun command(
        bodies: List<String>,
        gallery: List<String> = emptyList(),
        tags: List<String>,
    ): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = "$token 제목",
            kicker = "부제",
            summary = "요약",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = HERO,
            cardImageUrl = CARD,
            galleryImageUrls = gallery,
            tags = tags,
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = bodies.map { UpsertIdolGlowArticleSectionCommand(heading = null, body = it, note = null) },
        )

    private fun seedArticle(): Long =
        transactionTemplate.execute {
            val issue =
                IdolGlowIssue.create(
                    slug = issueSlug,
                    volume = VOLUME_BASE + Random.nextInt(VOLUME_RANGE),
                    issueDate = LocalDate.of(2001, 5, 1),
                    coverImageUrl = COVER,
                    teaser = "$token 소개 문구",
                )
            issue.addArticle(IdolGlowArticle.create(issue, "$token-article", draft()))
            idolglowIssueRepository.save(issue).articles.first().id
        }!!

    private fun draft(): IdolGlowArticleDraft =
        IdolGlowArticleDraft(
            title = "$token 제목",
            kicker = "부제",
            summary = "요약",
            heroImageUrl = HERO,
            cardImageUrl = CARD,
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            highlightQuote = null,
            sections = listOf(IdolGlowArticleSectionDraft(heading = "소제목", body = "처음 문단", note = null)),
            galleryImageUrls = listOf(HERO),
            tags = listOf("트렌드"),
        )

    companion object {
        private const val VOLUME_BASE = 100_000
        private const val VOLUME_RANGE = 200_000
        private const val HERO = "https://example.com/hero.jpg"
        private const val CARD = "https://example.com/card.jpg"
        private const val COVER = "https://example.com/cover.jpg"
    }
}
