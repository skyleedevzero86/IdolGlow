package com.sleekydz86.idolglow.comment.adapter

import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.util.UUID

@DisplayName("공용 좋아요 주소로 누르는 댓글 좋아요")
class CommentLikePathPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired private lateinit var reactionUseCase: CommentReactionUseCase

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("내 댓글에 좋아요를 누르면 400 COMMENT_SELF_REACTION 이고 좋아요가 남지 않는다")
    @Test
    fun selfLikeRejected() {
        // given
        val writer = member()
        val commentId = comment(writer)

        // when
        val result = mockMvc.perform(post(likePath(commentId)).header(HttpHeaders.AUTHORIZATION, bearer(writer)))

        // then
        result.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COMMENT_SELF_REACTION"))
        assertEquals(0, likeRows(commentId))
    }

    @DisplayName("싫어요를 누른 회원이 좋아요를 누르면 싫어요가 지워지고 좋아요만 남는다")
    @Test
    fun likeReplacesDislike() {
        // given
        val commentId = comment(member())
        val voter = member()
        reactionUseCase.react(commentId, voter.id, CommentReaction.DISLIKE)

        // when
        val result = mockMvc.perform(post(likePath(commentId)).header(HttpHeaders.AUTHORIZATION, bearer(voter)))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.liked").value(true))
            .andExpect(jsonPath("$.likeCount").value(1))
        assertEquals(1, likeRows(commentId))
        assertEquals(0, dislikeRows(commentId))
    }

    @DisplayName("싫어요만 누른 회원이 좋아요 취소를 보내도 싫어요는 그대로 남는다")
    @Test
    fun unlikeKeepsDislike() {
        // given
        val commentId = comment(member())
        val voter = member()
        reactionUseCase.react(commentId, voter.id, CommentReaction.DISLIKE)

        // when
        val result = mockMvc.perform(delete(likePath(commentId)).header(HttpHeaders.AUTHORIZATION, bearer(voter)))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.liked").value(false))
        assertEquals(1, dislikeRows(commentId))
    }

    @DisplayName("좋아요를 누른 회원이 취소하면 좋아요가 지워진다")
    @Test
    fun unlikeRemovesLike() {
        // given
        val commentId = comment(member())
        val voter = member()
        reactionUseCase.react(commentId, voter.id, CommentReaction.LIKE)

        // when
        val result = mockMvc.perform(delete(likePath(commentId)).header(HttpHeaders.AUTHORIZATION, bearer(voter)))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.likeCount").value(0))
        assertEquals(0, likeRows(commentId))
    }

    @DisplayName("없는 댓글에 좋아요를 누르면 예전처럼 404 LIKE_TARGET_NOT_FOUND 다")
    @Test
    fun missingCommentKeepsLikeErrorCode() {
        // given
        val voter = member()

        // when
        val result = mockMvc.perform(post(likePath(Long.MAX_VALUE)).header(HttpHeaders.AUTHORIZATION, bearer(voter)))

        // then
        result.andExpect(status().isNotFound).andExpect(jsonPath("$.errorCode").value("LIKE_TARGET_NOT_FOUND"))
    }

    private fun likePath(commentId: Long): String = "/api/likes/CONTENT_COMMENT/$commentId"

    private fun comment(writer: User): Long {
        val key = UUID.randomUUID().toString().take(12)
        return commentUseCase
            .create(
                CreateContentCommentCommand(
                    userId = writer.id,
                    targetType = ContentTargetType.ARTICLE,
                    targetKey = key,
                    targetTitle = "제목 $key",
                    targetPath = "/contents/$key",
                    contentMarkdown = "공용 좋아요 댓글",
                    parentId = null,
                ),
            ).id
    }

    private fun likeRows(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from content_likes where target_type = 'CONTENT_COMMENT' and target_key = ?",
            Int::class.java,
            commentId.toString(),
        )!!

    private fun dislikeRows(commentId: Long): Int =
        jdbcTemplate.queryForObject(
            "select count(*) from comment_dislikes where comment_id = ?",
            Int::class.java,
            commentId,
        )!!

    private fun bearer(user: User): String {
        val token = jwtProvider.generateToken(user.id, user.role)
        return "Bearer ${token.accessToken}"
    }

    private fun member(): User {
        val suffix =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        return userJpaRepository.save(User(email = "cl$suffix@test.com", nickname = Nickname.of("l$suffix")))
    }
}
