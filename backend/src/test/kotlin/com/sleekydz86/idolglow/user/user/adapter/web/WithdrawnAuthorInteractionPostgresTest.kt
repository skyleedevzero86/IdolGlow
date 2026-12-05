package com.sleekydz86.idolglow.user.user.adapter.web

import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowcommunity.application.port.out.GlowCommunityPostPort
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.productpackage.discovery.infrastructure.ProductDiscoveryQueryRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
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
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("탈퇴 회원의 글에 대한 새 행동과 집계")
class WithdrawnAuthorInteractionPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var applicationContext: ApplicationContext

    @Autowired
    private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired
    private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired
    private lateinit var postPort: GlowCommunityPostPort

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
        listOf("product_review_helpful_votes", "product_review_reports").forEach { table ->
            jdbcTemplate.update("delete from $table where review_id in ($TOKEN_REVIEWS)", "${fixture.token}%")
        }
        fixture.cleanup()
    }

    @DisplayName("V11 탈퇴 회원의 하나뿐인 리뷰를 관리자가 비공개로 바꾸고 되돌려도 성공하고 리뷰 수는 0 그대로다")
    @Test
    fun adminHidesWithdrawnAuthorsOnlyReview() {
        // given
        val leaver = fixture.member()
        val admin = fixture.member()
        val review = fixture.review(leaver, hidden = false)
        jdbcTemplate.update("update products set review_count = 1, rating_sum = 5 where id = ?", review.product.id)
        userWithdrawalService.withdraw(leaver.id)

        // when
        val hidden = statusOf(patch("/admin/reviews/${review.id}/hide"), admin, "ADMIN")
        val afterHide = aggregate(review.product.id)
        val shown = statusOf(post("/admin/reviews/${review.id}/unhide"), admin, "ADMIN")
        val afterUnhide = aggregate(review.product.id)

        // then
        assertEquals(listOf(OK, OK), listOf(hidden, shown))
        assertEquals(listOf(0L to 0L, 0L to 0L), listOf(afterHide, afterUnhide))
    }

    @DisplayName("V10 탈퇴 회원의 리뷰에는 도움돼요와 신고를 새로 할 수 없고 없는 리뷰와 같은 400 이다")
    @Test
    fun withdrawnAuthorsReviewRejectsHelpfulAndReport() {
        // given
        val leaver = fixture.member()
        val member = fixture.member()
        val review = fixture.review(leaver, hidden = false)
        val base = "/products/${review.product.id}/reviews/${review.id}"
        userWithdrawalService.withdraw(leaver.id)

        // when
        val helpful = statusOf(post("$base/helpful"), member)
        val report = statusOf(json(post("$base/reports"), """{"reason":"부적절한 내용"}"""), member)

        // then
        assertEquals(listOf(BAD_REQUEST, BAD_REQUEST), listOf(helpful, report))
        assertEquals(0, count("select count(*) from product_review_helpful_votes where review_id = ?", review.id))
        assertEquals(0, count("select count(*) from product_review_reports where review_id = ?", review.id))
    }

    @DisplayName("V10 탈퇴 회원의 커뮤니티 글에는 전용 좋아요와 신고 주소로도 새로 할 수 없고 404 다")
    @Test
    fun withdrawnAuthorsPostRejectsLikeAndReport() {
        // given
        val leaver = fixture.member()
        val member = fixture.member()
        val post = fixture.post(leaver, blinded = false)
        userWithdrawalService.withdraw(leaver.id)

        // when
        val like = statusOf(post("/api/glow-community/posts/${post.id}/like"), member)
        val report = statusOf(post("/api/glow-community/posts/${post.id}/report"), member)

        // then
        assertEquals(listOf(NOT_FOUND, NOT_FOUND), listOf(like, report))
        assertEquals(0, count("select like_count + report_count from glow_community_posts where id = ?", post.id))
    }

    @DisplayName("V2 탈퇴 회원의 댓글에는 답글을 새로 달 수 없고 없는 댓글과 같은 400 이며 답글이 저장되지 않는다")
    @Test
    fun withdrawnAuthorsCommentRejectsReply() {
        // given
        val leaver = fixture.member()
        val member = fixture.member()
        val review = fixture.review(fixture.member(), hidden = false)
        val parent = fixture.comment(leaver, review.product.id.toString(), deleted = false)
        userWithdrawalService.withdraw(leaver.id)
        val body =
            """{"targetType":"PRODUCT","targetKey":"${review.product.id}","contentMarkdown":"${fixture.token} 답글",""" +
                """"parentId":${parent.id}}"""

        // when
        val status = statusOf(json(post("/api/comments"), body), member)

        // then
        assertEquals(BAD_REQUEST, status)
        assertEquals(0, count("select count(*) from content_comments where parent_id = ?", parent.id))
    }

    @DisplayName("H1 탈퇴 회원의 글은 키워드 재료인 최신 글과 인기 글 조회에서 빠진다")
    @Test
    fun withdrawnAuthorsPostLeavesKeywordSources() {
        // given
        val leaver = fixture.member()
        val post = fixture.post(leaver, blinded = false)
        fixture.createdAt("glow_community_posts", post.id, LocalDateTime.now().plusYears(FAR_YEARS))
        fixture.likePost(post.id, TOP_LIKES)
        val before = listOf(postPort.findRecentVisible(1), postPort.findPopularVisible(1)).map { it.single().id }

        // when
        userWithdrawalService.withdraw(leaver.id)
        val after = listOf(postPort.findRecentVisible(1), postPort.findPopularVisible(1)).map { it.firstOrNull()?.id }

        // then
        assertEquals(listOf(post.id, post.id), before)
        assertEquals(listOf(false, false), after.map { it == post.id })
    }

    @DisplayName("V7 인기 상품 순서는 탈퇴 회원의 리뷰 별점을 세지 않는다")
    @Test
    fun popularOrderIgnoresWithdrawnAuthorsReview() {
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

    @DisplayName("같은 커뮤니티 글에 회원 12명이 동시에 댓글을 달아도 저장된 댓글 수가 12 다")
    @Test
    fun concurrentCommentsKeepCommentCountExact() {
        // given
        val post = fixture.post(fixture.member(), blinded = false)
        val writers = (1..WRITERS).map { fixture.member() }
        val start = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(WRITERS)

        // when
        val futures =
            writers.map { writer ->
                executor.submit<Unit> {
                    start.await()
                    commentUseCase.create(commandOf(writer, post.id))
                }
            }
        start.countDown()
        futures.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        executor.shutdown()

        // then
        assertEquals(WRITERS, count("select comment_count from glow_community_posts where id = ?", post.id))
    }

    private fun commandOf(
        writer: User,
        postId: Long,
    ) = CreateContentCommentCommand(
        userId = writer.id,
        targetType = ContentTargetType.GLOW_COMMUNITY_POST,
        targetKey = postId.toString(),
        targetTitle = "글",
        targetPath = "/glow?post=$postId",
        contentMarkdown = "${fixture.token} 동시 댓글",
        parentId = null,
    )

    private fun statusOf(
        request: MockHttpServletRequestBuilder,
        member: User,
        role: String = "USER",
    ): Int =
        mockMvc
            .perform(request.with(user(member.id.toString()).roles(role)))
            .andReturn()
            .response.status

    private fun json(
        request: MockHttpServletRequestBuilder,
        body: String,
    ): MockHttpServletRequestBuilder = request.contentType(MediaType.APPLICATION_JSON).content(body)

    private fun aggregate(productId: Long): Pair<Long, Long> =
        jdbcTemplate.queryForObject(
            "select review_count, rating_sum from products where id = ?",
            { row, _ -> row.getLong(1) to row.getLong(2) },
            productId,
        )!!

    private fun count(
        sql: String,
        id: Long,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, id)!!

    companion object {
        private const val TOKEN_REVIEWS = "select id from product_reviews where content like ?"
        private const val OK = 200
        private const val BAD_REQUEST = 400
        private const val NOT_FOUND = 404
        private const val WRITERS = 12
        private const val FAR_YEARS = 50L
        private const val TOP_LIKES = 2_000_000_000L
        private const val ALL_PRODUCTS = 100_000
        private const val WAIT_SECONDS = 60L
    }
}
