package com.sleekydz86.idolglow.archive.adapter.web

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate

@DisplayName("회원용 아카이브 추천 강좌 조회 API")
class ArchiveCoursePublicApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private val asAdmin = user("1").roles("ADMIN")

    private val today: LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        fixture = GlowFeedFixture(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        jdbcTemplate.update("delete from archive_course_details")
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
    }

    @DisplayName("발행된 글의 강좌 상세는 로그인 없이 저장한 그대로 볼 수 있다")
    @Test
    fun anonymousReadsPublishedCourse() {
        // given
        val article = fixture.article(today, "${fixture.token} 추천 강좌 글")
        putCourse(article)

        // when
        val result = mockMvc.perform(get(publicPath(article)))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.articleId").value(article.id))
            .andExpect(jsonPath("$.fee").value(60_000))
            .andExpect(jsonPath("$.capacity").value("열두 명 😀 日本語 中文"))
            .andExpect(jsonPath("$.classTime").value("매주 토요일"))
            .andExpect(jsonPath("$.weeks.length()").value(2))
            .andExpect(jsonPath("$.faqs[0].answer").value("네"))
    }

    @DisplayName("발행 전인 호의 글은 강좌 상세가 있어도 404 ARCHIVE_ARTICLE_NOT_FOUND 다")
    @Test
    fun hidesCourseOfScheduledIssue() {
        // given
        val scheduled = fixture.article(today.plusMonths(1), "${fixture.token} 예약 강좌 글")
        putCourse(scheduled)

        // when
        val result = mockMvc.perform(get(publicPath(scheduled)))

        // then
        result
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_ARTICLE_NOT_FOUND"))
    }

    @DisplayName("강좌 상세가 없는 글은 404 ARCHIVE_COURSE_NOT_FOUND 이고 없는 글은 404 ARCHIVE_ARTICLE_NOT_FOUND 다")
    @Test
    fun missingCourseAndArticle() {
        // given
        val article = fixture.article(today, "${fixture.token} 강좌 없는 글")
        val unknown = "/api/idolglow/issues/${article.issueSlug}/articles/no-such-article/course"

        // when
        val noCourse = mockMvc.perform(get(publicPath(article)))
        val noArticle = mockMvc.perform(get(unknown))

        // then
        noCourse.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_COURSE_NOT_FOUND"))
        noArticle.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("ARCHIVE_ARTICLE_NOT_FOUND"))
    }

    private fun putCourse(article: GlowFeedFixture.FeedArticle) {
        val admin = "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"
        mockMvc
            .perform(put(admin).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(CLASSIFY))
            .andExpect(status().isOk)
        mockMvc
            .perform(put("$admin/course").with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(COURSE))
            .andExpect(status().isOk)
    }

    private fun publicPath(article: GlowFeedFixture.FeedArticle): String =
        "/api/idolglow/issues/${article.issueSlug}/articles/${article.articleSlug}/course"

    companion object {
        private const val CLASSIFY = """{"group":"glow","subMenu":"glowRecommendedCourse"}"""
        private const val COURSE =
            """{"fee":60000,"capacity":"열두 명 😀 日本語 中文","classTime":"매주 토요일","place":"성수동",""" +
                """"supplies":"운동화","intro":"소개","weeks":["1주차","2주차"],"cautions":[],"tips":[],""" +
                """"faqs":[{"question":"초보도 되나요?","answer":"네"}]}"""
    }
}
