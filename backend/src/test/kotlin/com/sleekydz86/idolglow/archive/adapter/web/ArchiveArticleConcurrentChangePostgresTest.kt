package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.idolglowissue.application.IdolGlowAdminUseCase
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleCommand
import com.sleekydz86.idolglow.idolglowissue.application.dto.UpsertIdolGlowArticleSectionCommand
import com.sleekydz86.idolglow.idolglowissue.domain.IssueCategory
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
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

@DisplayName("같은 글을 두 관리자가 동시에 바꿀 때의 아카이브 버전")
class ArchiveArticleConcurrentChangePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    @Autowired private lateinit var idolGlowAdminUseCase: IdolGlowAdminUseCase

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    private val asAdmin = user("1").roles("ADMIN")

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 동시 변경 글")
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from archive_course_details")
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
    }

    @DisplayName("동시에 들어온 분류 변경 두 건은 서로 다른 버전을 받고 변경 기록의 버전이 겹치지 않는다")
    @Test
    fun concurrentClassificationsGetDistinctVersions() {
        // given
        val rounds = (1..ROUNDS).map { round -> if (round % 2 == 1) TRAVEL_PAIR else GLOW_PAIR }

        // when
        val statuses = rounds.flatMap { pair -> together(pair.map { body -> { put(archivePath(), body) } }) }

        // then
        val expected = (1L..(ROUNDS * 2)).toList()
        assertEquals(List(ROUNDS * 2) { 200 }, statuses)
        assertEquals(expected, outboxVersions())
        assertEquals(expected.last(), storedVersion())
    }

    @DisplayName("강좌 상세 넣기와 분류 변경이 동시에 와도 둘 다 버전을 받고 분류 변경이 남는다")
    @Test
    fun concurrentCourseAndClassificationBothApply() {
        // given
        put(archivePath(), course(membersOnly = false))

        // when
        val statuses =
            (1..ROUNDS).flatMap { round ->
                together(
                    listOf(
                        { put("${archivePath()}/course", courseDetail("$round 명")) },
                        { put(archivePath(), course(membersOnly = round % 2 == 1)) },
                    ),
                )
            }

        // then
        val expected = (1L..(1 + ROUNDS * 2)).toList()
        assertEquals(List(ROUNDS * 2) { 200 }, statuses)
        assertEquals(expected, outboxVersions())
        assertEquals(expected.last(), storedVersion())
        assertEquals(ROUNDS % 2 == 1, storedMembersOnly())
    }

    @DisplayName("K2 같은 글에 첫 강좌 상세 두 건이 동시에 와도 둘 다 200 이고 줄은 하나이며 나중 것은 고친 것으로 버전을 받는다")
    @Test
    fun concurrentFirstCoursesBothApply() {
        // given
        put(archivePath(), course(membersOnly = false))
        val coursePath = "${archivePath()}/course"

        // when
        val rounds =
            (1..ROUNDS).map { round ->
                jdbcTemplate.update("delete from archive_course_details where article_id = ?", article.id)
                val statuses =
                    together(
                        listOf(
                            { put(coursePath, courseDetail("$round 명 A")) },
                            { put(coursePath, courseDetail("$round 명 B")) },
                        ),
                    )
                statuses to courseRows()
            }

        // then
        val expected = (1L..(1 + ROUNDS * 2)).toList()
        assertEquals(List(ROUNDS) { listOf(OK, OK) to 1 }, rounds)
        assertEquals(expected, outboxVersions())
        assertEquals(expected.last(), storedVersion())
    }

    @DisplayName("기사 수정과 분류 변경이 동시에 와도 분류가 지워지지 않고 둘 다 버전을 받는다")
    @Test
    fun concurrentArticleUpdateKeepsClassification() {
        // given
        put(archivePath(), TRAVEL_PAIR.first())
        updateArticle("요약 0")
        val path = "/admin/issues/${article.issueSlug}/articles/${storedSlug()}/archive"

        // when
        val statuses =
            (1..ROUNDS).flatMap { round ->
                together(
                    listOf(
                        { updateArticle("요약 $round") },
                        { put(path, travel(membersOnly = round % 2 == 1)) },
                    ),
                )
            }

        // then
        val expected = (1L..(2 + ROUNDS * 2)).toList()
        assertEquals(List(ROUNDS * 2) { 200 }, statuses)
        assertEquals(expected, outboxVersions())
        assertEquals(expected.last(), storedVersion())
        assertEquals(ROUNDS % 2 == 1, storedMembersOnly())
        assertEquals("TRAVEL", storedGroup())
    }

    private fun updateArticle(summary: String): Int {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken("1", "", listOf(SimpleGrantedAuthority("ROLE_ADMIN")))
        try {
            idolGlowAdminUseCase.updateArticle(article.issueSlug, storedSlug(), articleCommand(summary))
        } finally {
            SecurityContextHolder.clearContext()
        }
        return OK
    }

    private fun articleCommand(summary: String): UpsertIdolGlowArticleCommand =
        UpsertIdolGlowArticleCommand(
            title = "${fixture.token} 동시 변경 글",
            kicker = "부제",
            summary = summary,
            category = IssueCategory.ARTICLE,
            formatLabel = "아티클",
            heroImageUrl = "https://example.com/hero.jpg",
            cardImageUrl = "https://example.com/card.jpg",
            tags = listOf("트렌드"),
            authorName = "기자",
            authorEmail = "writer@example.com",
            creditLine = "크레딧",
            sections = listOf(UpsertIdolGlowArticleSectionCommand(heading = null, body = "본문", note = null)),
        )

    private fun travel(membersOnly: Boolean): String =
        """{"group":"travel","subMenu":"mustEat","membersOnly":$membersOnly}"""

    private fun storedSlug(): String =
        jdbcTemplate.queryForObject("select slug from idolglow_articles where id = ?", String::class.java, article.id)!!

    private fun storedGroup(): String? =
        jdbcTemplate.queryForObject(
            "select archive_group from idolglow_articles where id = ?",
            String::class.java,
            article.id,
        )

    private fun together(calls: List<() -> Int>): List<Int> {
        val pool = Executors.newFixedThreadPool(calls.size)
        val barrier = CyclicBarrier(calls.size)
        val tasks =
            calls.map { call ->
                Callable {
                    barrier.await(10, TimeUnit.SECONDS)
                    call()
                }
            }
        return pool.invokeAll(tasks).map { it.get(30, TimeUnit.SECONDS) }.also { pool.shutdown() }
    }

    private fun put(
        path: String,
        body: String,
    ): Int =
        mockMvc
            .perform(put(path).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(body))
            .andReturn()
            .response.status

    private fun archivePath(): String = "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    private fun course(membersOnly: Boolean): String =
        """{"group":"glow","subMenu":"glowRecommendedCourse","membersOnly":$membersOnly}"""

    private fun courseDetail(capacity: String): String =
        objectMapper.writeValueAsString(
            mapOf(
                "fee" to 60_000,
                "capacity" to capacity,
                "classTime" to "매주 토요일 14:00~16:00",
                "place" to "서울 성수동 스튜디오",
                "supplies" to "편한 옷과 운동화",
                "intro" to "소개",
                "weeks" to listOf("1주차 기본기"),
                "cautions" to emptyList<String>(),
                "tips" to emptyList<String>(),
                "faqs" to emptyList<Map<String, String>>(),
            ),
        )

    private fun outboxVersions(): List<Long> =
        jdbcTemplate.queryForList(
            "select version from archive_outbox where target_type = 'ARTICLE' and target_id = ? order by version, id",
            Long::class.java,
            article.id,
        )

    private fun storedVersion(): Long =
        jdbcTemplate.queryForObject(
            "select archive_version from idolglow_articles where id = ?",
            Long::class.java,
            article.id,
        )!!

    private fun courseRows(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from archive_course_details where article_id = ?",
            Int::class.java,
            article.id,
        )!!

    private fun storedMembersOnly(): Boolean =
        jdbcTemplate.queryForObject(
            "select archive_members_only from idolglow_articles where id = ?",
            Boolean::class.java,
            article.id,
        )!!

    companion object {
        private const val ROUNDS = 10
        private const val OK = 200
        private val TRAVEL_PAIR =
            listOf(
                """{"group":"travel","subMenu":"mustEat","membersOnly":false}""",
                """{"group":"travel","subMenu":"travelExperience","membersOnly":false}""",
            )
        private val GLOW_PAIR =
            listOf(
                """{"group":"glow","subMenu":"academy","membersOnly":false}""",
                """{"group":"glow","subMenu":"schoolExperience","membersOnly":false}""",
            )
    }
}
