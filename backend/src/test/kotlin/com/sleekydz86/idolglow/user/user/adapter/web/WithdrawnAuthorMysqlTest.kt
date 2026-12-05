package com.sleekydz86.idolglow.user.user.adapter.web

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.productpackage.discovery.infrastructure.ProductDiscoveryQueryRepository
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.application.UserWithdrawalService
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDateTime

@DisplayName("탈퇴 회원의 글 가리기 (MySQL)")
class WithdrawnAuthorMysqlTest : MysqlIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var applicationContext: ApplicationContext

    @Autowired
    private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired
    private lateinit var discoveryRepository: ProductDiscoveryQueryRepository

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
        jdbcTemplate.update("delete from content_comments where content_markdown like ?", "${fixture.token}%")
        fixture.cleanup()
    }

    @DisplayName("H1 H7 MySQL에서도 탈퇴 회원의 글은 공개 조회 다섯 곳에서 빠지고 사용으로 되돌리면 다시 나온다")
    @Test
    fun publicQueriesHideAndRestoreOnMysql() {
        // given
        val leaver = fixture.member()
        val review = fixture.review(leaver, hidden = false)
        val productId = review.product.id
        fixture.comment(leaver, productId.toString(), deleted = false)
        val post = fixture.post(leaver, blinded = false)
        fixture.likePost(post.id, TOP_LIKES)
        val paths =
            listOf(
                "/api/glow/feed?category=recent&size=50",
                "/api/glow-community/posts?size=20",
                "/api/glow-community/highlights",
                "/api/comments?targetType=PRODUCT&targetKey=$productId",
                "/products/$productId/reviews",
            )
        val before = paths.map(::shows)

        // when
        userWithdrawalService.withdraw(leaver.id)
        val hidden = paths.map(::shows)
        jdbcTemplate.update("update users set account_status = 'APPROVED' where id = ?", leaver.id)
        val restored = paths.map(::shows)

        // then
        assertEquals(List(paths.size) { true }, before)
        assertEquals(List(paths.size) { false }, hidden)
        assertEquals(List(paths.size) { true }, restored)
    }

    @DisplayName("H1 MySQL에서도 GLOW 전체 보기는 탈퇴 회원의 리뷰·댓글·커뮤니티 글 카드를 각각 뺀다")
    @Test
    fun feedDropsEachCardKindOnMysql() {
        // given
        val leaver = fixture.member()
        val review = fixture.review(leaver, hidden = false)
        val comment = fixture.comment(leaver, review.product.id.toString(), deleted = false)
        val post = fixture.post(leaver, blinded = false)
        fixture.createdAt("product_reviews", review.id, FAR.plusMinutes(1))
        fixture.createdAt("content_comments", comment.id, FAR.plusMinutes(2))
        fixture.createdAt("glow_community_posts", post.id, FAR.plusMinutes(3))
        val cards = setOf("PRODUCT_REVIEW-${review.id}", "COMMENT-${comment.id}", "COMMUNITY_POST-${post.id}")
        val before = feedCards(cards)

        // when
        userWithdrawalService.withdraw(leaver.id)
        val after = feedCards(cards)

        // then
        assertEquals(cards, before)
        assertEquals(emptySet<String>(), after)
    }

    @DisplayName("V10 V14 MySQL에서도 탈퇴 회원의 글에는 좋아요·평가·답글·도움돼요를 새로 할 수 없다")
    @Test
    fun newActionsAreRejectedOnMysql() {
        // given
        val leaver = fixture.member()
        val member = fixture.member()
        val review = fixture.review(leaver, hidden = false)
        val productId = review.product.id
        val comment = fixture.comment(leaver, productId.toString(), deleted = false)
        val post = fixture.post(leaver, blinded = false)
        val reply =
            """{"targetType":"PRODUCT","targetKey":"$productId","contentMarkdown":"${fixture.token} 답글",""" +
                """"parentId":${comment.id}}"""
        userWithdrawalService.withdraw(leaver.id)

        // when
        val statuses =
            listOf(
                post("/api/likes/PRODUCT_REVIEW/${review.id}"),
                post("/api/likes/CONTENT_COMMENT/${comment.id}"),
                post("/api/glow-community/posts/${post.id}/like"),
                json(put("/api/comments/${comment.id}/reaction"), """{"reaction":"LIKE"}"""),
                json(post("/api/comments"), reply),
                post("/products/$productId/reviews/${review.id}/helpful"),
            ).map { statusOf(it, member) }

        // then
        assertEquals(listOf(NOT_FOUND, NOT_FOUND, NOT_FOUND, NOT_FOUND, BAD_REQUEST, BAD_REQUEST), statuses)
    }

    @DisplayName("V7 MySQL에서도 인기 상품 순서는 탈퇴 회원의 리뷰 별점을 세지 않는다")
    @Test
    fun popularOrderIgnoresWithdrawnAuthorsReviewOnMysql() {
        // given
        val leaver = fixture.member()
        val reviewed = fixture.review(leaver, hidden = false).product.id
        val plain = fixture.review(fixture.member(), hidden = true).product.id
        val before = discoveryRepository.findPopularProductIds(ALL_PRODUCTS).filter { it in setOf(reviewed, plain) }

        // when
        userWithdrawalService.withdraw(leaver.id)
        val after = discoveryRepository.findPopularProductIds(ALL_PRODUCTS).filter { it in setOf(reviewed, plain) }

        // then
        assertEquals(listOf(reviewed, plain), before)
        assertEquals(listOf(plain, reviewed), after)
    }

    private fun feedCards(candidates: Set<String>): Set<String> {
        val body =
            mockMvc
                .perform(get("/api/glow/feed").param("size", "50"))
                .andReturn()
                .response
                .getContentAsString(Charsets.UTF_8)
        return JsonPath.read<List<String>>(body, "$.items[*].id").filter { it in candidates }.toSet()
    }

    private fun shows(path: String): Boolean =
        mockMvc
            .perform(get(path))
            .andReturn()
            .response
            .getContentAsString(Charsets.UTF_8)
            .contains(fixture.token)

    private fun statusOf(
        request: MockHttpServletRequestBuilder,
        member: User,
    ): Int =
        mockMvc
            .perform(request.with(user(member.id.toString()).roles("USER")))
            .andReturn()
            .response.status

    private fun json(
        request: MockHttpServletRequestBuilder,
        body: String,
    ): MockHttpServletRequestBuilder = request.contentType(MediaType.APPLICATION_JSON).content(body)

    companion object {
        private val FAR: LocalDateTime = LocalDateTime.of(2097, 7, 1, 0, 0)
        private const val NOT_FOUND = 404
        private const val BAD_REQUEST = 400
        private const val TOP_LIKES = 2_000_000_000L
        private const val ALL_PRODUCTS = 100_000
    }
}
