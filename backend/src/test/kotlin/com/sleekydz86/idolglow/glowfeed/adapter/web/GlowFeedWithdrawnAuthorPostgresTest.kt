package com.sleekydz86.idolglow.glowfeed.adapter.web

import com.jayway.jsonpath.JsonPath
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.comment.infrastructure.ContentCommentJpaRepository
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.glowfeed.GlowFeedFixture
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.context.ApplicationContext
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime

@DisplayName("GLOW 전체 보기에서 탈퇴 회원의 글 가리기")
class GlowFeedWithdrawnAuthorPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var applicationContext: ApplicationContext

    @Autowired
    private lateinit var commentJpaRepository: ContentCommentJpaRepository

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    private lateinit var fixture: GlowFeedFixture

    private val extraCommentIds = mutableListOf<Long>()

    private var minute = 0L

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
        extraCommentIds.forEach { jdbcTemplate.update("DELETE FROM content_comments WHERE id = ?", it) }
        fixture.cleanup()
    }

    @DisplayName("H1 탈퇴 회원의 리뷰·댓글·커뮤니티 글은 피드에서 빠지고 다른 회원의 것은 남는다")
    @Test
    fun withdrawnAuthorsCardsAreHidden() {
        // given
        val leaver = fixture.member()
        val stayer = fixture.member()
        val gone = cardsOf(leaver)
        val kept = cardsOf(stayer)

        // when
        val before = myCards(gone + kept)
        setStatus(leaver, "WITHDRAWN")
        val after = myCards(gone + kept)

        // then
        assertEquals((gone + kept).toSet(), before)
        assertEquals(kept.toSet(), after)
    }

    @DisplayName("V3 H4 탈퇴 회원의 글과 댓글에 다른 회원이 단 댓글·답글도 피드에서 빠진다")
    @Test
    fun commentsUnderWithdrawnAuthorsContentAreHidden() {
        // given
        val leaver = fixture.member()
        val stayer = fixture.member()
        val post = fixture.post(leaver, blinded = false)
        val onPost = postComment(stayer, post.id, parent = null)
        val root = postComment(leaver, fixture.post(stayer, blinded = false).id, parent = null)
        val reply = postComment(stayer, root.targetKey.toLong(), parent = root)
        val cards = listOf("COMMENT-${onPost.id}", "COMMENT-${reply.id}")

        // when
        val before = myCards(cards)
        setStatus(leaver, "WITHDRAWN")
        val after = myCards(cards)

        // then
        assertEquals(cards.toSet(), before)
        assertEquals(emptySet<String>(), after)
    }

    @DisplayName("H8 H7 정지 회원의 카드는 남고 탈퇴 회원을 사용으로 되돌리면 카드가 다시 나온다")
    @Test
    fun suspendedStaysAndRestoredReturns() {
        // given
        val suspended = fixture.member()
        val restored = fixture.member()
        val cards = cardsOf(suspended) + cardsOf(restored)
        setStatus(suspended, "SUSPENDED")
        setStatus(restored, "WITHDRAWN")

        // when
        setStatus(restored, "APPROVED")
        val shown = myCards(cards)

        // then
        assertEquals(cards.toSet(), shown)
    }

    private fun cardsOf(author: User): List<String> {
        val review = fixture.review(author, hidden = false)
        val comment = fixture.comment(author, review.product.id.toString(), deleted = false)
        val post = fixture.post(author, blinded = false)
        future("product_reviews", review.id)
        future("content_comments", comment.id)
        future("glow_community_posts", post.id)
        return listOf("PRODUCT_REVIEW-${review.id}", "COMMENT-${comment.id}", "COMMUNITY_POST-${post.id}")
    }

    private fun postComment(
        author: User,
        postId: Long,
        parent: ContentComment?,
    ): ContentComment {
        val comment =
            parent?.reply(author.id, "글", "/glow?post=$postId", "${fixture.token} 답글")
                ?: ContentComment.create(
                    userId = author.id,
                    targetType = ContentTargetType.GLOW_COMMUNITY_POST,
                    targetKey = postId.toString(),
                    targetTitle = "글",
                    targetPath = "/glow?post=$postId",
                    contentMarkdown = "${fixture.token} 댓글",
                )
        val saved = commentJpaRepository.save(comment)
        extraCommentIds += saved.id
        future("content_comments", saved.id)
        return saved
    }

    private fun future(
        table: String,
        id: Long,
    ) {
        fixture.createdAt(table, id, BASE.plusMinutes(minute++))
    }

    private fun myCards(candidates: List<String>): Set<String> {
        val body =
            mockMvc
                .perform(get("/api/glow/feed").param("size", "50"))
                .andReturn()
                .response
                .getContentAsString(StandardCharsets.UTF_8)
        return JsonPath.read<List<String>>(body, "$.items[*].id").filter { it in candidates }.toSet()
    }

    private fun setStatus(
        user: User,
        status: String,
    ) {
        jdbcTemplate.update("update users set account_status = ? where id = ?", status, user.id)
    }

    companion object {
        private val BASE: LocalDateTime = LocalDateTime.of(2097, 6, 1, 0, 0)
    }
}
