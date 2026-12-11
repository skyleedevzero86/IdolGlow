package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDate

@DisplayName("관리자 아카이브 추천 강좌 API")
class AdminArchiveCourseApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var objectMapper: ObjectMapper

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private lateinit var article: GlowFeedFixture.FeedArticle

    private val asAdmin = user("1").roles("ADMIN")

    private val asMember = user("2").roles("USER")

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
        article = fixture.article(LocalDate.now(IdolGlowDateTimes.ZONE), "${fixture.token} 추천 강좌 글")
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from archive_course_details")
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
    }

    @DisplayName("강좌 상세는 관리자만 넣고 볼 수 있고 거절된 요청은 아무것도 남기지 않는다")
    @Test
    fun courseIsAdminOnly() {
        // given
        classify(COURSE)
        val body = json(course())

        // when
        val anonymousPut = mockMvc.perform(put(path()).contentType(MediaType.APPLICATION_JSON).content(body))
        val memberPut =
            mockMvc.perform(put(path()).with(asMember).contentType(MediaType.APPLICATION_JSON).content(body))
        val anonymousGet = mockMvc.perform(get(path()))
        val memberGet = mockMvc.perform(get(path()).with(asMember))

        // then
        anonymousPut.andExpect(status().isUnauthorized)
        memberPut.andExpect(status().isForbidden)
        anonymousGet.andExpect(status().isUnauthorized)
        memberGet.andExpect(status().isForbidden)
        assertEquals(0, rowCount())
        assertEquals(listOf(1L), versions())
    }

    @DisplayName("K1 추천 강좌로 분류하지 않은 글에는 400 ARCHIVE_COURSE_NOT_ALLOWED 로 넣지 못한다")
    @Test
    fun rejectsArticleThatIsNotCourse() {
        // given
        val body = course()

        // when
        val unclassified = putCourse(body)
        classify("""{"group":"glow","subMenu":"academy"}""")
        val academy = putCourse(body)

        // then
        unclassified
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_ALLOWED"))
        academy
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_ALLOWED"))
        assertEquals(0, rowCount())
        assertEquals(listOf(1L), versions())
    }

    @DisplayName("K2 V2 같은 글에 다시 넣으면 줄은 하나이고 둘째 값이 남으며 바뀔 때마다 글의 변경 기록이 하나씩 는다")
    @Test
    fun putTwiceKeepsOneRowAndRecordsChanges() {
        // given
        classify(COURSE)
        val first = course()
        val second =
            course() +
                mapOf(
                    "fee" to 75_000,
                    "capacity" to "  열두 명 😀 日本語 中文 İ  ",
                    "weeks" to listOf("1주차 기본기", "2주차 안무"),
                    "faqs" to listOf(mapOf("question" to "초보도 되나요?", "answer" to "네, 기본기부터 합니다.")),
                )

        // when
        val created = putCourse(first)
        val updated = putCourse(second)
        val same = putCourse(second)
        val loaded = mockMvc.perform(get(path()).with(asAdmin))

        // then
        created.andExpect(status().isOk).andExpect(jsonPath("$.fee").value(60_000))
        updated.andExpect(status().isOk)
        same.andExpect(status().isOk)
        loaded
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.articleId").value(article.id))
            .andExpect(jsonPath("$.fee").value(75_000))
            .andExpect(jsonPath("$.capacity").value("열두 명 😀 日本語 中文 İ"))
            .andExpect(jsonPath("$.weeks.length()").value(2))
            .andExpect(jsonPath("$.weeks[1]").value("2주차 안무"))
            .andExpect(jsonPath("$.faqs[0].question").value("초보도 되나요?"))
            .andExpect(jsonPath("$.faqs[0].answer").value("네, 기본기부터 합니다."))
        assertEquals(1, rowCount())
        assertEquals(listOf(1L, 2L, 3L), versions())
        assertEquals(
            listOf("CREATED", "UPDATED", "UPDATED"),
            jdbcTemplate.queryForList(
                "select change_type from archive_outbox where target_id = ? order by version",
                String::class.java,
                article.id,
            ),
        )
    }

    @DisplayName("K12 강좌 상세만 지우는 것은 관리자만 할 수 있고 지우면 분류는 남고 글의 변경 기록이 하나 는다")
    @Test
    fun removesOnlyCourse() {
        // given
        classify(COURSE)
        putCourse(course())

        // when
        val anonymous = mockMvc.perform(delete(path()))
        val member = mockMvc.perform(delete(path()).with(asMember))
        val afterRejected = rowCount()
        val removed = mockMvc.perform(delete(path()).with(asAdmin))
        val loaded = mockMvc.perform(get(path()).with(asAdmin))
        val classification = mockMvc.perform(get(archivePath()).with(asAdmin))

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(1, afterRejected)
        removed.andExpect(status().isNoContent)
        loaded
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_FOUND"))
        classification
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.subMenu").value("glowRecommendedCourse"))
        assertEquals(0, rowCount())
        assertEquals(listOf(1L, 2L, 3L), versions())
    }

    @DisplayName("K12 강좌 상세가 없는 글에서 지우면 404 ARCHIVE_COURSE_NOT_FOUND 이고 변경 기록이 늘지 않는다")
    @Test
    fun removingMissingCourseChangesNothing() {
        // given
        classify(COURSE)
        putCourse(course())
        mockMvc.perform(delete(path()).with(asAdmin))

        // when
        val again = mockMvc.perform(delete(path()).with(asAdmin))

        // then
        again
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_FOUND"))
        assertEquals(listOf(1L, 2L, 3L), versions())
    }

    @DisplayName("K3 K4 K5 한계 값까지는 자르지 않고 받는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = ["가", "😀", "あ", "中", "İ"])
    fun acceptsValuesAtLimits(unit: String) {
        // given
        classify(COURSE)
        val line = unit.repeat(LINE_MAX)
        val body =
            course() +
                mapOf(
                    "fee" to FEE_MAX,
                    "capacity" to line,
                    "intro" to unit.repeat(INTRO_MAX),
                    "weeks" to List(WEEK_MAX) { line },
                    "cautions" to List(LIST_MAX) { line },
                    "tips" to List(LIST_MAX) { line },
                    "faqs" to List(LIST_MAX) { mapOf("question" to line, "answer" to unit.repeat(ANSWER_MAX)) },
                )

        // when
        val result = putCourse(body)

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.fee").value(FEE_MAX))
            .andExpect(jsonPath("$.capacity").value(line))
            .andExpect(jsonPath("$.weeks.length()").value(WEEK_MAX))
            .andExpect(jsonPath("$.faqs.length()").value(LIST_MAX))
        assertEquals(unit.repeat(INTRO_MAX), stored("intro"))
        assertEquals(line, stored("capacity"))
    }

    @DisplayName("K3 K4 K5 K6 한 칸만 어겨도 400 ARCHIVE_COURSE_INVALID 이고 아무것도 남기지 않는다")
    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = [
            "fee-negative", "fee-over", "fee-missing", "capacity-blank", "capacity-long", "classTime-blank",
            "place-blank", "supplies-blank", "intro-long", "weeks-empty", "weeks-many", "week-blank", "week-long",
            "cautions-many", "caution-blank", "tips-many", "tip-long", "faqs-many", "faq-question-blank",
            "faq-answer-blank", "faq-answer-long", "week-null", "faq-null",
        ],
    )
    fun rejectsOneBrokenField(case: String) {
        // given
        classify(COURSE)
        val body = course() + broken(case)

        // when
        val result = putCourse(body)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_INVALID"))
        assertEquals(0, rowCount())
        assertEquals(listOf(1L), versions())
    }

    @DisplayName("C4 K7 하위 메뉴를 다른 값으로 바꾸거나 글을 지우면 강좌 상세도 지워진다")
    @Test
    fun removesCourseWhenSubMenuChangesOrArticleIsDeleted() {
        // given
        classify(COURSE)
        putCourse(course()).andExpect(status().isOk)

        // when
        classify("""{"group":"glow","subMenu":"academy"}""")
        val afterReclassify = rowCount()
        classify(COURSE)
        putCourse(course()).andExpect(status().isOk)
        val beforeDelete = rowCount()
        mockMvc
            .perform(delete("/admin/issues/${article.issueSlug}/articles/${article.articleSlug}").with(asAdmin))
            .andExpect(status().is2xxSuccessful)

        // then
        assertEquals(0, afterReclassify)
        assertEquals(1, beforeDelete)
        assertEquals(0, rowCount())
    }

    @DisplayName("B7 소개는 맨 앞과 맨 뒤 공백을 빼고 저장하며 공백만 다른 요청은 변경으로 기록하지 않는다")
    @Test
    fun trimsIntro() {
        // given
        classify(COURSE)
        val first = course() + mapOf("intro" to " \u00A0\n$INTRO \u00A0 ")
        val second = course() + mapOf("intro" to "$INTRO\n\n")

        // when
        val created = putCourse(first)
        val same = putCourse(second)

        // then
        created.andExpect(status().isOk).andExpect(jsonPath("$.intro").value(INTRO))
        same.andExpect(status().isOk)
        assertEquals(INTRO, stored("intro"))
        assertEquals(listOf(1L, 2L), versions())
    }

    @DisplayName("K11 회원 전용만 바꾸면 강좌 상세가 남고 아카이브에서 빼면 지워진다")
    @Test
    fun keepsCourseUntilArticleLeavesArchive() {
        // given
        classify(COURSE)
        putCourse(course()).andExpect(status().isOk)

        // when
        classify("""{"group":"glow","subMenu":"glowRecommendedCourse","membersOnly":true}""")
        val afterMembersOnly = rowCount()
        mockMvc.perform(delete(archivePath()).with(asAdmin)).andExpect(status().isNoContent)

        // then
        assertEquals(1, afterMembersOnly)
        assertEquals(0, rowCount())
    }

    @DisplayName("K11 하위 메뉴는 그대로 두고 글의 제목·요약·본문만 고치면 강좌 상세가 그대로 남는다")
    @Test
    fun keepsCourseWhenOnlyArticleTextChanges() {
        // given
        classify(COURSE)
        putCourse(course()).andExpect(status().isOk)
        val before = stored("intro")

        // when
        val updated =
            mockMvc.perform(
                put("/admin/issues/${article.issueSlug}/articles/${article.articleSlug}")
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(json(articleTextOnly())),
            )

        // then
        updated.andExpect(status().isOk)
        assertEquals(1, rowCount())
        assertEquals(before, stored("intro"))
        assertEquals("${fixture.token} 제목만 고친 글", storedTitle())
    }

    @DisplayName("K7 호를 지우면 그 호의 글에 붙은 강좌 상세도 지워진다")
    @Test
    fun removesCourseWhenIssueIsDeleted() {
        // given
        classify(COURSE)
        putCourse(course()).andExpect(status().isOk)

        // when
        val deleted = mockMvc.perform(delete("/admin/issues/${article.issueSlug}").with(asAdmin))

        // then
        deleted.andExpect(status().is2xxSuccessful)
        assertEquals(0, rowCount())
    }

    @DisplayName("강좌 상세가 없는 글은 404 ARCHIVE_COURSE_NOT_FOUND 이고 없는 글은 404 ARCHIVE_ARTICLE_NOT_FOUND 다")
    @Test
    fun missingCourseAndArticle() {
        // given
        classify(COURSE)
        val unknownArticle = "/admin/issues/${article.issueSlug}/articles/no-such-article/archive/course"

        // when
        val noCourse = mockMvc.perform(get(path()).with(asAdmin))
        val noArticle = mockMvc.perform(get(unknownArticle).with(asAdmin))

        // then
        noCourse.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_FOUND"))
        noArticle.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_ARTICLE_NOT_FOUND"))
    }

    private fun broken(case: String): Map<String, Any?> = BROKEN.getValue(case)

    private fun course(): Map<String, Any?> =
        mapOf(
            "fee" to 60_000,
            "capacity" to "12명",
            "classTime" to "매주 토요일 14:00~16:00",
            "place" to "서울 성수동 스튜디오",
            "supplies" to "편한 옷과 운동화",
            "intro" to "## 소개\n기본기부터 배우는 4주 과정입니다.",
            "weeks" to listOf("1주차 기본기"),
            "cautions" to listOf("수업 10분 전에 도착해 주세요."),
            "tips" to listOf("물을 챙겨 오세요."),
            "faqs" to emptyList<Map<String, String>>(),
        )

    private fun json(body: Map<String, Any?>): String = objectMapper.writeValueAsString(body)

    private fun articleTextOnly(): Map<String, Any?> =
        mapOf(
            "title" to "${fixture.token} 제목만 고친 글",
            "kicker" to "부제",
            "summary" to "고친 요약",
            "category" to "ARTICLE",
            "formatLabel" to "아티클",
            "heroImageUrl" to "https://example.com/hero.jpg",
            "cardImageUrl" to "https://example.com/card.jpg",
            "galleryImageUrls" to emptyList<String>(),
            "tags" to listOf("트렌드"),
            "authorName" to "기자",
            "authorEmail" to "writer@example.com",
            "creditLine" to "크레딧",
            "sections" to listOf(mapOf("heading" to null, "body" to "고친 본문", "note" to null)),
        )

    private fun storedTitle(): String? =
        jdbcTemplate.queryForObject("select title from idolglow_articles where id = ?", String::class.java, article.id)

    private fun putCourse(body: Map<String, Any?>): ResultActions =
        mockMvc.perform(put(path()).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(json(body)))

    private fun classify(body: String) {
        mockMvc
            .perform(put(archivePath()).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk)
    }

    private fun archivePath(): String = "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    private fun path(): String = "${archivePath()}/course"

    private fun rowCount(): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from archive_course_details where article_id = ?",
            Int::class.java,
            article.id,
        )!!

    private fun versions(): List<Long> =
        jdbcTemplate.queryForList(
            "select version from archive_outbox where target_type = 'ARTICLE' and target_id = ? order by version",
            Long::class.java,
            article.id,
        )

    private fun stored(column: String): String? =
        jdbcTemplate.queryForObject(
            "select $column from archive_course_details where article_id = ?",
            String::class.java,
            article.id,
        )

    companion object {
        private const val COURSE = """{"group":"glow","subMenu":"glowRecommendedCourse"}"""
        private const val INTRO = "## 소개\n  둘째 줄 😀"
        private const val LINE_MAX = 200
        private const val ANSWER_MAX = 1_000
        private const val INTRO_MAX = 20_000
        private const val WEEK_MAX = 24
        private const val LIST_MAX = 20
        private const val FEE_MAX = 2_000_000_000L
        private val BROKEN: Map<String, Map<String, Any?>> =
            mapOf(
                "fee-negative" to mapOf("fee" to -1),
                "fee-over" to mapOf("fee" to FEE_MAX + 1),
                "fee-missing" to mapOf("fee" to null),
                "capacity-blank" to mapOf("capacity" to "   "),
                "capacity-long" to mapOf("capacity" to "가".repeat(LINE_MAX + 1)),
                "classTime-blank" to mapOf("classTime" to ""),
                "place-blank" to mapOf("place" to ""),
                "supplies-blank" to mapOf("supplies" to ""),
                "intro-long" to mapOf("intro" to "😀".repeat(INTRO_MAX + 1)),
                "weeks-empty" to mapOf("weeks" to emptyList<String>()),
                "weeks-many" to mapOf("weeks" to List(WEEK_MAX + 1) { "주차" }),
                "week-null" to mapOf("weeks" to listOf("1주차", null)),
                "faq-null" to mapOf("faqs" to listOf(null)),
                "week-blank" to mapOf("weeks" to listOf("1주차", " ")),
                "week-long" to mapOf("weeks" to listOf("中".repeat(LINE_MAX + 1))),
                "cautions-many" to mapOf("cautions" to List(LIST_MAX + 1) { "주의" }),
                "caution-blank" to mapOf("cautions" to listOf("")),
                "tips-many" to mapOf("tips" to List(LIST_MAX + 1) { "팁" }),
                "tip-long" to mapOf("tips" to listOf("あ".repeat(LINE_MAX + 1))),
                "faqs-many" to mapOf("faqs" to List(LIST_MAX + 1) { mapOf("question" to "질문", "answer" to "답") }),
                "faq-question-blank" to mapOf("faqs" to listOf(mapOf("question" to " ", "answer" to "답"))),
                "faq-answer-blank" to mapOf("faqs" to listOf(mapOf("question" to "질문", "answer" to ""))),
                "faq-answer-long" to
                    mapOf("faqs" to listOf(mapOf("question" to "질문", "answer" to "İ".repeat(ANSWER_MAX + 1)))),
            )
    }
}
