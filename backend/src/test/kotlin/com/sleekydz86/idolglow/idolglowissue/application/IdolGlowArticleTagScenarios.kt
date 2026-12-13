package com.sleekydz86.idolglow.idolglowissue.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleSectionCommand
import com.sleekydz86.idolglow.idolglowissue.domain.IssueCategory
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import java.time.LocalDate

class IdolGlowArticleTagScenarios(
    applicationContext: ApplicationContext,
) {
    private val idolGlowAdminUseCase = applicationContext.getBean(IdolGlowAdminUseCase::class.java)
    private val jdbcTemplate = applicationContext.getBean(JdbcTemplate::class.java)
    private val fixture = GlowFeedFixture(applicationContext)
    private val adminId = fixture.member().id
    private val article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 태그 글")

    init {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(adminId.toString(), "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
    }

    fun cleanup() {
        SecurityContextHolder.clearContext()
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        jdbcTemplate.update("delete from users where id = ?", adminId)
    }

    fun update(tags: List<String>) {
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

    fun storedTags(): List<String> =
        jdbcTemplate.queryForList(
            "select tag_name from idolglow_article_tags where article_id = ? order by display_order",
            String::class.java,
            article.id,
        )

    fun tagRowIds(): List<Long> =
        jdbcTemplate.queryForList(
            "select id from idolglow_article_tags where article_id = ? order by display_order",
            Long::class.java,
            article.id,
        )
}
