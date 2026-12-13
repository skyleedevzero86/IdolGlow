package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleSectionCommand
import com.sleekydz86.idolglow.idolglowissue.domain.IssueCategory
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDate

@DisplayName("기사 태그의 대소문자만 바꾸기 (MySQL)")
class IdolGlowArticleTagCaseMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    private var adminId: Long = 0

    @BeforeEach
    fun setUp() {
        fixture = GlowFeedFixture(applicationContext)
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 태그 글")
        adminId = fixture.member().id
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(adminId.toString(), "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
    }

    @AfterEach
    fun tearDown() {
        SecurityContextHolder.clearContext()
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        jdbcTemplate.update("delete from users where id = ?", adminId)
    }

    @DisplayName("관리자가 태그의 대소문자만 바꿔 고쳐도 저장되고 바꾼 이름으로 남는다")
    @Test
    fun updatesTagWhenOnlyCaseChanges() {
        // given
        update(listOf("kpop", "트렌드"))

        // when
        update(listOf("KPOP", "트렌드"))

        // then
        assertEquals(listOf("KPOP", "트렌드"), storedTags())
    }

    private fun update(tags: List<String>) {
        idolGlowAdminUseCase.updateArticle(article.issueSlug, storedSlug(), command(tags))
    }

    private fun command(tags: List<String>): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = "${fixture.token} 태그 글",
            kicker = "부제",
            summary = "요약",
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            tags = tags,
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = listOf(UpsertIdolGlowArticleSectionCommand(heading = null, body = "본문", note = null)),
        )

    private fun storedSlug(): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, article.id)!!

    private fun storedTags(): List<String> =
        jdbcTemplate.queryForList(
            "select tag_name from idolglow_article_tags where article_id = ? order by display_order",
            String::class.java,
            article.id,
        )
}
