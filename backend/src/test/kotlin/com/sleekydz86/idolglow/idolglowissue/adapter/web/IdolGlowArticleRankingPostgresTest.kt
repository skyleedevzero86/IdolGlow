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
import org.junit.jupiter.params.provider.ValueSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDate

@DisplayName("웹진 기사 카드 정렬 API")
class IdolGlowArticleRankingPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var applicationContext: ApplicationContext

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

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
        fixture.cleanup()
    }

    @DisplayName("최신순·인기순·공감순으로 다시 정렬하고 예약 호 기사는 빼며 비회원도 볼 수 있다")
    @Test
    fun sortsPublishedArticles() {
        // given
        val today = LocalDate.now(IdolGlowDateTimes.ZONE)
        val oldest = fixture.article(today.minusDays(OLDEST_DAYS), "${fixture.token} 오래된 기사")
        val middle = fixture.article(today.minusDays(MIDDLE_DAYS), "${fixture.token} 중간 기사")
        val newest = fixture.article(today, "${fixture.token} 최신 기사")
        val scheduled = fixture.article(today.plusMonths(1), "${fixture.token} 예약 기사")
        fixture.react("ARTICLE", null, oldest.key, count = 40)
        fixture.react("ARTICLE", null, middle.key, count = 10)
        fixture.react(null, "ARTICLE", middle.key, count = 45)
        val member = fixture.member()
        mockMvc.perform(post("/api/likes/ARTICLE/${newest.key}").with(user(member.id.toString()).roles("USER")))
        val mine = listOf(oldest, middle, newest, scheduled).map { it.key }

        // when
        val latest = mockMvc.perform(articles("latest"))
        val popular = mockMvc.perform(articles("popular"))
        val likes = mockMvc.perform(articles("likes"))
        val asMember = mockMvc.perform(articles("latest").with(user(member.id.toString()).roles("USER")))

        // then
        assertEquals(listOf(newest.key, middle.key, oldest.key), keys(latest, mine))
        assertEquals(listOf(middle.key, oldest.key, newest.key), keys(popular, mine))
        assertEquals(listOf(oldest.key, middle.key, newest.key), keys(likes, mine))
        val popularBody = bodyOf(popular)
        val middleCard = "$.items[?(@.likeTargetKey == '${middle.key}')]"
        assertEquals(listOf(10), JsonPath.read<List<Int>>(popularBody, "$middleCard.likeCount"))
        assertEquals(listOf(45), JsonPath.read<List<Int>>(popularBody, "$middleCard.viewerCount"))
        assertEquals(listOf(middle.volume), JsonPath.read<List<Int>>(popularBody, "$middleCard.volume"))
        val newestCard = "$.items[?(@.likeTargetKey == '${newest.key}')]"
        val memberBody = bodyOf(asMember)
        assertEquals(listOf(true), JsonPath.read<List<Boolean>>(memberBody, "$newestCard.liked"))
        assertEquals(listOf(false), JsonPath.read<List<Boolean>>(popularBody, "$newestCard.liked"))
    }

    @DisplayName("상세 없는 추천 강좌는 쪽을 나누기 전에 빠져 6개씩 끝까지 넘겨도 빠지거나 겹치는 글이 없다")
    @ParameterizedTest(name = "sort={0}")
    @ValueSource(strings = ["latest", "popular", "likes"])
    fun pagesBySixWithoutUnreadyCourses(sort: String) {
        // given
        val today = LocalDate.now(IdolGlowDateTimes.ZONE)
        val before = totalOf(page(sort, 0))
        val written = (0L until WRITTEN_COUNT).map { fixture.article(today.minusDays(it), "${fixture.token} 글 $it") }
        val (unready, ready) = written.partition { written.indexOf(it) % UNREADY_EVERY == 0 }
        unready.forEach {
            jdbcTemplate.update(
                "update idolglow_articles set archive_group = 'GLOW', " +
                    "archive_sub_menu = 'GLOW_RECOMMENDED_COURSE' where id = ?",
                it.id,
            )
        }
        val liked = ready[LIKED_INDEX]
        val viewed = ready[VIEWED_INDEX]
        fixture.react("ARTICLE", null, unready.first().key, count = 9)
        fixture.react("ARTICLE", null, liked.key, count = 3)
        fixture.react(null, "ARTICLE", viewed.key, count = 5)
        val leading = mapOf("popular" to listOf(viewed, liked), "likes" to listOf(liked))[sort].orEmpty()
        val expected = (leading + (ready - leading.toSet())).map { it.key }

        // when
        val pages = mutableListOf(page(sort, 0))
        while (JsonPath.read(pages.last(), "$.hasNext")) pages += page(sort, pages.size)

        // then
        val sizes = pages.map { JsonPath.read<List<String>>(it, "$.items[*].likeTargetKey").size }
        val keys = pages.flatMap { JsonPath.read<List<String>>(it, "$.items[*].likeTargetKey") }
        assertEquals(before + ready.size, totalOf(pages.first()))
        assertEquals(before + ready.size, keys.size)
        assertEquals(keys.distinct(), keys)
        assertEquals(List(sizes.size - 1) { HOME_PAGE_SIZE }, sizes.dropLast(1))
        assertEquals(expected, keys.filter { key -> written.any { it.key == key } })
    }

    private fun page(
        sort: String,
        number: Int,
    ): String =
        bodyOf(
            mockMvc.perform(
                get("/api/idolglow/articles")
                    .param("sort", sort)
                    .param("page", number.toString())
                    .param("size", HOME_PAGE_SIZE.toString()),
            ),
        )

    private fun totalOf(body: String): Int = JsonPath.read(body, "$.totalElements")

    private fun bodyOf(result: ResultActions): String =
        result
            .andExpect(status().isOk)
            .andReturn()
            .response
            .contentAsString

    private fun articles(sort: String) = get("/api/idolglow/articles").param("sort", sort).param("size", "50")

    private fun keys(
        result: ResultActions,
        mine: List<String>,
    ): List<String> {
        val body = bodyOf(result)
        return JsonPath.read<List<String>>(body, "$.items[*].likeTargetKey").filter { it in mine }
    }

    companion object {
        private const val OLDEST_DAYS = 20L
        private const val MIDDLE_DAYS = 10L
        private const val HOME_PAGE_SIZE = 6
        private const val WRITTEN_COUNT = 17L
        private const val UNREADY_EVERY = 4
        private const val LIKED_INDEX = 7
        private const val VIEWED_INDEX = 10
    }
}
