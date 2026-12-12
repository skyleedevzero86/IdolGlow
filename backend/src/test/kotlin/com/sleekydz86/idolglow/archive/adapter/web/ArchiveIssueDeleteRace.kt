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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate
import java.util.concurrent.Callable
import java.util.concurrent.CyclicBarrier
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class ArchiveIssueDeleteRace(
    context: WebApplicationContext,
) {
    private val jdbcTemplate = context.getBean(JdbcTemplate::class.java)
    private val objectMapper = context.getBean(ObjectMapper::class.java)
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

    fun courseArticle(round: Int): GlowFeedFixture.FeedArticle {
        val article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 강좌 호 삭제 $round")
        articleIds += article.id
        check(put(archivePath(article), GLOW_COURSE) == OK)
        return article
    }

    fun deleteWhilePuttingCourse(article: GlowFeedFixture.FeedArticle): List<Int> =
        together(
            listOf(
                { remove(article) },
                { put("${archivePath(article)}/course", objectMapper.writeValueAsString(courseDetail())) },
            ),
        )

    fun courseRows(articleId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from archive_course_details where article_id = ?",
            Int::class.java,
            articleId,
        )!!

    fun deleteWhileClassifying(article: GlowFeedFixture.FeedArticle): List<Int> =
        together(
            listOf(
                { remove(article) },
                { put(archivePath(article), TRAVEL_EXPERIENCE) },
            ),
        )

    fun deleteWhileRenaming(
        article: GlowFeedFixture.FeedArticle,
        round: Int,
    ): List<Int> =
        together(
            listOf(
                { remove(article) },
                { put(articlePath(article), objectMapper.writeValueAsString(renamed(round))) },
            ),
        )

    fun deleteWhileAdding(
        article: GlowFeedFixture.FeedArticle,
        round: Int,
    ): List<Int> =
        together(
            listOf(
                { remove(article) },
                { post(articlesPath(article), objectMapper.writeValueAsString(renamed(round))) },
            ),
        )

    fun addedTitle(round: Int): String = "${fixture.token} 제목을 바꾼 글 $round"

    fun articleRowsTitled(title: String): Int =
        jdbcTemplate.queryForObject("select count(*) from idolglow_articles where title = ?", Int::class.java, title)!!

    fun issueRows(issueSlug: String): Int =
        jdbcTemplate.queryForObject("select count(*) from idolglow_issues where slug = ?", Int::class.java, issueSlug)!!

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
        articleIds.forEach { id ->
            jdbcTemplate.update("delete from archive_outbox where target_id = ?", id)
            jdbcTemplate.update("delete from archive_course_details where article_id = ?", id)
        }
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

    private fun post(
        path: String,
        body: String,
    ): Int =
        mockMvc
            .perform(post(path).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
            .response.status

    private fun articlesPath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles"

    private fun articlePath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}"

    private fun renamed(round: Int): Map<String, Any?> =
        mapOf(
            "title" to addedTitle(round),
            "kicker" to "부제",
            "summary" to "요약",
            "category" to "ARTICLE",
            "formatLabel" to "아티클",
            "heroImageUrl" to "https://example.com/hero.jpg",
            "cardImageUrl" to "https://example.com/card.jpg",
            "galleryImageUrls" to emptyList<String>(),
            "tags" to listOf("트렌드"),
            "authorName" to "기자",
            "authorEmail" to "writer@example.com",
            "creditLine" to "크레딧",
            "sections" to listOf(mapOf("heading" to null, "body" to "본문", "note" to null)),
        )

    private fun courseDetail(): Map<String, Any?> =
        mapOf(
            "fee" to 60_000,
            "capacity" to "20 명",
            "classTime" to "매주 토요일 14:00~16:00",
            "place" to "서울 성수동 스튜디오",
            "supplies" to "편한 옷과 운동화",
            "intro" to "소개",
            "weeks" to listOf("1주차 기본기"),
            "cautions" to emptyList<String>(),
            "tips" to emptyList<String>(),
            "faqs" to emptyList<Map<String, String>>(),
        )

    private fun archivePath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    companion object {
        const val OK = 200
        const val CREATED = 201
        const val NO_CONTENT = 204
        const val NOT_FOUND = 404
        private const val BARRIER_SECONDS = 10L
        private const val CALL_SECONDS = 30L
        private const val TRAVEL_MUST_EAT = """{"group":"travel","subMenu":"mustEat","membersOnly":false}"""
        private const val GLOW_COURSE = """{"group":"glow","subMenu":"glowRecommendedCourse","membersOnly":false}"""
        private const val TRAVEL_EXPERIENCE =
            """{"group":"travel","subMenu":"travelExperience","membersOnly":false}"""
    }
}
