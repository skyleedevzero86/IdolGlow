package com.sleekydz86.idolglow.idolglowissue.adapter.web

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate

@DisplayName("아카이브 탭 글 목록 API")
class IdolGlowArchiveArticleListPostgresTest : PostgresIntegrationTest() {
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
        jdbcTemplate.update("delete from archive_outbox")
        fixture.cleanup()
    }

    @DisplayName("관리자가 글을 분류하면 그 묶음과 하위 메뉴의 목록에 올라오고 분류를 바꾸면 옮겨 가며 빼면 사라진다")
    @Test
    fun classifiedArticleAppearsInItsTab() {
        // given
        val food = fixture.article(today, "${fixture.token} 맛집 글 😀 日本語 中文")
        val plain = fixture.article(today.minusDays(1), "${fixture.token} 분류 안 한 글")
        val mine = listOf(food.key, plain.key)

        // when
        classify(food, """{"group":"travel","subMenu":"mustEat","membersOnly":true}""")
        val travel = keys(list("travel", null), mine)
        val mustEat = keys(list("travel", "mustEat"), mine)
        val lodging = keys(list("travel", "travelLodging"), mine)
        val news = keys(list("news", null), mine)
        val everything = bodyOf(list(null, null))
        classify(food, """{"group":"news"}""")
        val travelAfterMove = keys(list("travel", null), mine)
        val newsAfterMove = keys(list("news", null), mine)
        mockMvc.perform(delete(archivePath(food)).with(asAdmin)).andExpect(status().isNoContent)
        val newsAfterRemove = keys(list("news", null), mine)

        // then
        assertEquals(listOf(food.key), travel)
        assertEquals(listOf(food.key), mustEat)
        assertEquals(emptyList<String>(), lodging)
        assertEquals(emptyList<String>(), news)
        assertEquals(listOf<Any?>("travel", "mustEat", true), card(everything, food.key))
        assertEquals(listOf<Any?>(null, null, false), card(everything, plain.key))
        assertEquals(emptyList<String>(), travelAfterMove)
        assertEquals(listOf(food.key), newsAfterMove)
        assertEquals(emptyList<String>(), newsAfterRemove)
    }

    @DisplayName("묶음으로 거른 목록의 전체 수는 그 묶음의 글만 세고 발행 전인 호의 글은 넣지 않는다")
    @Test
    fun totalCountsOnlyFilteredAndPublished() {
        // given
        val before = total(list("glow", null))
        val beforeAcademy = total(list("glow", "academy"))
        val academy = fixture.article(today, "${fixture.token} 아카데미 글")
        val course = fixture.article(today.minusDays(1), "${fixture.token} 추천 강좌 글")
        val scheduled = fixture.article(today.plusMonths(1), "${fixture.token} 예약 글")
        classify(academy, """{"group":"glow","subMenu":"academy"}""")
        classify(course, """{"group":"glow","subMenu":"glowRecommendedCourse"}""")
        putCourse(course)
        classify(scheduled, """{"group":"glow","subMenu":"academy"}""")

        // when
        val firstPage = mockMvc.perform(list("glow", null, size = "1"))

        // then
        firstPage
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.items.length()").value(1))
            .andExpect(jsonPath("$.items[0].likeTargetKey").value(academy.key))
            .andExpect(jsonPath("$.totalElements").value(before + 2))
            .andExpect(jsonPath("$.hasNext").value(true))
        assertEquals(beforeAcademy + 1, total(list("glow", "academy")))
    }

    @DisplayName("강좌 상세가 없는 추천 강좌 글은 묶음·하위 메뉴·전체 목록에서 모두 빠지고 상세를 넣으면 오르며 상세를 지우면 다시 빠진다")
    @Test
    fun courseWithoutDetailIsLeftOutOfEveryList() {
        // given
        val course = fixture.article(today, "${fixture.token} 상세 없는 강좌 글 😀 日本語 中文")
        val mine = listOf(course.key)
        classify(course, """{"group":"glow","subMenu":"glowRecommendedCourse"}""")

        // when
        val groupWithout = keys(list("glow", null), mine)
        val subMenuWithout = keys(list("glow", "glowRecommendedCourse"), mine)
        val everythingWithout = keys(list(null, null), mine)
        putCourse(course)
        val groupWith = keys(list("glow", null), mine)
        val subMenuWith = keys(list("glow", "glowRecommendedCourse"), mine)
        val everythingWith = keys(list(null, null), mine)
        mockMvc.perform(delete("${archivePath(course)}/course").with(asAdmin)).andExpect(status().isNoContent)
        val subMenuAfterRemove = keys(list("glow", "glowRecommendedCourse"), mine)
        val everythingAfterRemove = keys(list(null, null), mine)

        // then
        assertEquals(emptyList<String>(), groupWithout)
        assertEquals(emptyList<String>(), subMenuWithout)
        assertEquals(emptyList<String>(), everythingWithout)
        assertEquals(mine, groupWith)
        assertEquals(mine, subMenuWith)
        assertEquals(mine, everythingWith)
        assertEquals(emptyList<String>(), subMenuAfterRemove)
        assertEquals(emptyList<String>(), everythingAfterRemove)
        assertEquals(1, articleCount(course))
    }

    @DisplayName("인기순·공감순도 묶음과 하위 메뉴로 거른 글만 정렬하고 다른 묶음의 글은 공감이 많아도 넣지 않는다")
    @Test
    fun sortsWithinFilteredTab() {
        // given
        val fewLikes = fixture.article(today, "${fixture.token} 공감 적은 맛집 글")
        val manyLikes = fixture.article(today.minusDays(1), "${fixture.token} 공감 많은 맛집 글")
        val manyViews = fixture.article(today.minusDays(2), "${fixture.token} 조회 많은 맛집 글")
        val otherGroup = fixture.article(today, "${fixture.token} 소식 글")
        listOf(fewLikes, manyLikes, manyViews).forEach { classify(it, """{"group":"travel","subMenu":"mustEat"}""") }
        classify(otherGroup, """{"group":"news"}""")
        fixture.react("ARTICLE", "ARTICLE", fewLikes.key, count = 1)
        fixture.react("ARTICLE", null, manyLikes.key, count = 5)
        fixture.react(null, "ARTICLE", manyViews.key, count = 8)
        fixture.react("ARTICLE", null, otherGroup.key, count = 50)
        val mine = listOf(fewLikes, manyLikes, manyViews, otherGroup).map { it.key }

        // when
        val popularTab = keys(list("travel", "mustEat", sort = "popular"), mine)
        val likesTab = keys(list("travel", "mustEat", sort = "likes"), mine)
        val popularGroup = keys(list("travel", null, sort = "popular"), mine)
        val likesGroup = keys(list("travel", null, sort = "likes"), mine)

        // then
        assertEquals(listOf(manyViews.key, manyLikes.key, fewLikes.key), popularTab)
        assertEquals(listOf(manyLikes.key, fewLikes.key, manyViews.key), likesTab)
        assertEquals(popularTab, popularGroup)
        assertEquals(likesTab, likesGroup)
    }

    @DisplayName("모르는 묶음이나 묶음과 맞지 않는 하위 메뉴로 거르면 400 ARCHIVE_CLASSIFICATION_INVALID 다")
    @ParameterizedTest(name = "archiveGroup={0} archiveSubMenu={1}")
    @CsvSource(
        value = [
            "nope,",
            ",mustEat",
            "news,mustEat",
            "travel,nope",
            "TRAVEL,",
        ],
    )
    fun rejectsUnknownFilter(
        group: String?,
        subMenu: String?,
    ) {
        // given
        val request = list(group, subMenu)

        // when
        val result = mockMvc.perform(request)

        // then
        result
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("$.errorCode").value("ARCHIVE_CLASSIFICATION_INVALID"))
    }

    private fun classify(
        article: GlowFeedFixture.FeedArticle,
        body: String,
    ) {
        mockMvc
            .perform(put(archivePath(article)).with(asAdmin).contentType(MediaType.APPLICATION_JSON).content(body))
            .andExpect(status().isOk)
    }

    private fun putCourse(article: GlowFeedFixture.FeedArticle) {
        mockMvc
            .perform(
                put("${archivePath(article)}/course")
                    .with(asAdmin)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(COURSE_BODY),
            ).andExpect(status().isOk)
    }

    private fun articleCount(article: GlowFeedFixture.FeedArticle): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from idolglow_articles where id = ?",
            Int::class.java,
            article.id,
        )!!

    private fun archivePath(article: GlowFeedFixture.FeedArticle): String =
        "/admin/issues/${article.issueSlug}/articles/${article.articleSlug}/archive"

    private fun list(
        group: String?,
        subMenu: String?,
        size: String = "50",
        sort: String = "latest",
    ): MockHttpServletRequestBuilder {
        val request = get("/api/idolglow/articles").param("sort", sort).param("size", size)
        group?.let { request.param("archiveGroup", it) }
        subMenu?.let { request.param("archiveSubMenu", it) }
        return request
    }

    private fun bodyOf(request: MockHttpServletRequestBuilder): String =
        mockMvc
            .perform(request)
            .andExpect(status().isOk)
            .andReturn()
            .response
            .contentAsString

    private fun keys(
        request: MockHttpServletRequestBuilder,
        mine: List<String>,
    ): List<String> = JsonPath.read<List<String>>(bodyOf(request), "$.items[*].likeTargetKey").filter { it in mine }

    private fun total(request: MockHttpServletRequestBuilder): Int = JsonPath.read(bodyOf(request), "$.totalElements")

    private fun card(
        body: String,
        key: String,
    ): List<Any?> {
        val path = "$.items[?(@.likeTargetKey == '$key')]"
        return listOf("archiveGroup", "archiveSubMenu", "archiveMembersOnly")
            .map { JsonPath.read<List<Any?>>(body, "$path.$it").single() }
    }

    companion object {
        private const val COURSE_BODY =
            """{"fee":60000,"capacity":"12명","classTime":"매주 토요일","place":"서울","supplies":"운동화",""" +
                """"intro":"소개","weeks":["1주차"],"cautions":[],"tips":[],"faqs":[]}"""
    }
}
