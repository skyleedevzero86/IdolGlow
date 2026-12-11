package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ArchiveIssueDeleteRace(
    context: WebApplicationContext,
) {
    private val jdbcTemplate = context.getBean(JdbcTemplate::class.java)
    private val fixture = GlowFeedFixture(context as ApplicationContext)
    private val adminId = fixture.member().id
    private val asAdmin = user(adminId.toString()).roles("ADMIN")
    private val articleIds = mutableListOf<Long>()
    private val mockMvc: MockMvc =
        MockMvcBuilders
            .webAppContextSetup(context)
            .apply<DefaultMockMvcBuilder>(springSecurity())
            .build()

    fun classifiedArticle(round: Int): GlowFeedFixture.FeedArticle {
        val article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 호 삭제 $round")
        articleIds += article.id
        check(put(archivePath(article), TRAVEL_MUST_EAT) == OK)
        return article
    }

    fun deleteWhileClassifying(article: GlowFeedFixture.FeedArticle): List<Int> =
        together(
            listOf(
                { remove(article) },
                { put(archivePath(article), TRAVEL_EXPERIENCE) },
            ),
        )

    fun outboxRows(articleId: Long): List<Pair<Long, String>> =
        jdbcTemplate.query(
            "select version, change_type from archive_outbox where target_type = 'ARTICLE' and target_id = ? " +
                "order by version, id",
            { rs, _ -> rs.getLong("version") to rs.getString("change_type") },
            articleId,
        )

    fun articleRows(articleId: Long): Int =
        jdbcTemplate.queryForObject("select count(*) from idolglow_articles where id = ?", Int::class.java, articleId)!!

    fun cleanup() {
        articleIds.forEach { id -> jdbcTemplate.update("delete from archive_outbox where target_id = ?", id) }
        fixture.cleanup()
        jdbcTemplate.update("delete from admin_audit_logs where admin_user_id = ?", adminId)
        jdbcTemplate.update("delete from users where id = ?", adminId)
    }

    private fun remove(article: GlowFeedFixture.FeedArticle): Int =
        mockMvc
            .perform(delete("/admin/issues/${article.issueSlug}").with(asAdmin))
            .andReturn()
            .response.status

    private fun together(calls: List<() -> Int>): List<Int> {
        val pool = Executors.newFixedThreadPool(calls.size)
        val barrier = CyclicBarrier(calls.size)
        val tasks =
            calls.map { call ->
                Callable {
                    barrier.await(BARRIER_SECONDS, TimeUnit.SECONDS)
                    call()
                }
            }
        return pool.invokeAll(tasks).map { it.get(CALL_SECONDS, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    private fun put(
        path: String,
        body: String,
    ): Int =
        mockMvc
            .perform(put(path).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
            .response.status

    private fun archivePath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    companion object {
        const val OK = 200
        const val NO_CONTENT = 204
        const val NOT_FOUND = 404
        private const val BARRIER_SECONDS = 10L
        private const val CALL_SECONDS = 30L
        private const val TRAVEL_MUST_EAT = """{"group":"travel","subMenu":"mustEat","membersOnly":false}"""
        private const val TRAVEL_EXPERIENCE =
            """{"group":"travel","subMenu":"travelExperience","membersOnly":false}"""
    }
}
