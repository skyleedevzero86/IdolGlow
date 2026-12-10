package com.sleekydz86.idolglow.glowfeed.adapter.web

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.sql.Timestamp
import java.time.LocalDate
import java.time.LocalDateTime

@DisplayName("내 좋아요 목록 API")
class MyLikesPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var applicationContext: ApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        fixture = GlowFeedFixture(applicationContext)
    }

    @AfterEach
    fun tearDown() {
        fixture.cleanup()
    }

    @DisplayName("K1·R19·R20 좋아요를 누른 순서로 제목·경로를 주고, 숨긴 리뷰와 가린 댓글은 빼고, 끝난 행사는 남긴다")
    @Test
    fun likesListedNewestFirstWithFilters() {
        // given
        val liker = fixture.member()
        val author = fixture.member()
        val article = fixture.article(today().minusDays(1), "${fixture.token} 기사")
        val endedEvent = fixture.event(today().minusDays(2))
        val hiddenReview = fixture.review(author, hidden = true)
        val review = fixture.review(author, hidden = false)
        val product = review.product.id.toString()
        val blindedComment = fixture.comment(author, product, deleted = false, blinded = true)
        val post = fixture.post(author, blinded = false)
        val comment = fixture.comment(author, product, deleted = false)
        val eventKey = "${endedEvent.source}:${endedEvent.sourceId}"
        like(liker, "ARTICLE", article.key, 1)
        like(liker, "EVENT_INFO", eventKey, 2)
        like(liker, "PRODUCT_REVIEW", hiddenReview.id.toString(), 3)
        like(liker, "CONTENT_COMMENT", blindedComment.id.toString(), 4)
        likePost(liker, post.id, 5)
        like(liker, "CONTENT_COMMENT", comment.id.toString(), 6)

        // when
        val body = myLikes(liker)

        // then
        assertEquals(
            listOf("CONTENT_COMMENT", "GLOW_COMMUNITY_POST", "EVENT_INFO", "ARTICLE"),
            JsonPath.read<List<String>>(body, "$[*].targetType"),
        )
        assertEquals(
            listOf(comment.id.toString(), post.id.toString(), eventKey, article.key),
            JsonPath.read<List<String>>(body, "$[*].targetKey"),
        )
        assertEquals("${fixture.token} 행사", JsonPath.read<String>(body, "$[2].title"))
        assertEquals(
            "/glow?tab=trend&issue=${article.issueSlug}&article=${article.articleSlug}",
            JsonPath.read<String>(body, "$[3].path"),
        )
        assertTrue(JsonPath.read<List<String>>(body, "$[*].path").all { it.startsWith("/") })
    }

    @DisplayName("R19 블라인드된 지역사회 글 좋아요는 내 목록에서 빠지고 보이는 글만 남는다")
    @Test
    fun blindedCommunityPostExcluded() {
        // given
        val liker = fixture.member()
        val author = fixture.member()
        val blinded = fixture.post(author, blinded = true)
        val visible = fixture.post(author, blinded = false)
        likePost(liker, blinded.id, 2)
        likePost(liker, visible.id, 1)

        // when
        val body = myLikes(liker)

        // then
        assertEquals(listOf(visible.id.toString()), JsonPath.read<List<String>>(body, "$[*].targetKey"))
    }

    @DisplayName("K1 다른 회원의 좋아요는 내 목록에 나오지 않는다")
    @Test
    fun otherMembersLikesHidden() {
        // given
        val liker = fixture.member()
        val other = fixture.member()
        val article = fixture.article(today().minusDays(1), "${fixture.token} 남의 기사")
        like(other, "ARTICLE", article.key, 1)

        // when
        val body = myLikes(liker)

        // then
        assertEquals(0, JsonPath.read<List<Any>>(body, "$").size)
    }

    @DisplayName("R19 구분자가 없는 공연 좋아요 키는 목록에서 빠지고 나머지 좋아요는 그대로 나온다")
    @Test
    fun eventLikeWithoutSeparatorSkipped() {
        // given
        val liker = fixture.member()
        val article = fixture.article(today().minusDays(1), "${fixture.token} 기사")
        like(liker, "EVENT_INFO", "${fixture.token}없는키", 1)
        like(liker, "ARTICLE", article.key, 2)

        // when
        val body = myLikes(liker)

        // then
        assertEquals(listOf(article.key), JsonPath.read<List<String>>(body, "$[*].targetKey"))
    }

    @DisplayName("R20 좋아요가 101개면 최근 100개만 주고 가장 오래된 것은 뺀다")
    @Test
    fun likesCappedAtHundred() {
        // given
        val liker = fixture.member()
        val events = (0 until LIKE_COUNT).map { fixture.event(today().plusDays(3)) }
        events.forEachIndexed { index, ref ->
            like(liker, "EVENT_INFO", "${ref.source}:${ref.sourceId}", index.toLong())
        }

        // when
        val body = myLikes(liker)

        // then
        val keys = JsonPath.read<List<String>>(body, "$[*].targetKey")
        assertEquals(100, keys.size)
        assertFalse("${events.first().source}:${events.first().sourceId}" in keys)
        assertEquals("${events.last().source}:${events.last().sourceId}", keys.first())
    }

    @DisplayName("K4 비로그인은 401 이다")
    @Test
    fun anonymousUnauthorized() {
        // when
        val result = mockMvc.perform(get("/api/likes/me"))

        // then
        result.andExpect(status().isUnauthorized)
    }

    private fun myLikes(user: User): String =
        mockMvc
            .perform(get("/api/likes/me").header(HttpHeaders.AUTHORIZATION, bearer(user)))
            .andExpect(status().isOk)
            .andReturn()
            .response
            .contentAsString

    private fun like(
        user: User,
        type: String,
        key: String,
        minutes: Long,
    ) {
        val at = Timestamp.valueOf(BASE.plusMinutes(minutes))
        jdbcTemplate.update(
            "insert into content_likes (user_id, target_type, target_key, created_at, updated_at) " +
                "values (?, ?, ?, ?, ?)",
            user.id,
            type,
            key,
            at,
            at,
        )
    }

    private fun likePost(
        user: User,
        postId: Long,
        minutes: Long,
    ) {
        val at = Timestamp.valueOf(BASE.plusMinutes(minutes))
        jdbcTemplate.update(
            "insert into glow_community_likes (post_id, user_id, created_at, updated_at) values (?, ?, ?, ?)",
            postId,
            user.id,
            at,
            at,
        )
    }

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private fun today(): LocalDate = LocalDate.now(IdolGlowDateTimes.ZONE)

    private companion object {
        const val LIKE_COUNT = 101
        val BASE: LocalDateTime = LocalDateTime.of(2026, 11, 1, 9, 0)
    }
}
