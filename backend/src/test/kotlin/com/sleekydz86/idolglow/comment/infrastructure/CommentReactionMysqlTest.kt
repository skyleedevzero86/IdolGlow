package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.application.dto.ContentCommentTarget
import com.sleekydz86.idolglow.comment.application.dto.ContentCommentViewer
import com.sleekydz86.idolglow.comment.application.dto.CreateContentCommentCommand
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReactionUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReportUseCase
import com.sleekydz86.idolglow.comment.application.port.`in`.ContentCommentUseCase
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.support.ContentTargetType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.support.MysqlIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import java.util.UUID

@DisplayName("댓글 평가·신고 (MySQL)")
class CommentReactionMysqlTest : MysqlIntegrationTest() {
    @Autowired private lateinit var commentUseCase: ContentCommentUseCase

    @Autowired private lateinit var reactionUseCase: CommentReactionUseCase

    @Autowired private lateinit var reportUseCase: CommentReportUseCase

    @Autowired private lateinit var moderationUseCase: CommentModerationUseCase

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @DisplayName("MySQL 에서도 좋아요에서 싫어요로 바꾸면 한 줄만 남고 목록 수가 맞는다")
    @Test
    fun reactionSwitchOnMysql() {
        // given
        val target = key()
        val commentId = comment(user(), target)
        val voter = user()
        reactionUseCase.react(commentId, voter.id, CommentReaction.LIKE)

        // when
        reactionUseCase.react(commentId, voter.id, CommentReaction.DISLIKE)

        // then
        val shown = list(target, voter)
        assertEquals(0L, shown.likeCount)
        assertEquals(1L, shown.dislikeCount)
        assertEquals("DISLIKE", shown.myReaction)
    }

    @DisplayName("MySQL 에서도 200자 한글·이모지 사유를 그대로 저장하고 3건째에 가린다")
    @Test
    fun reportAndBlindOnMysql() {
        // given
        val target = key()
        val commentId = comment(user(), target)
        val reason = "가😀あ中".repeat(50)

        // when
        reportUseCase.report(commentId, user().id, reason)
        repeat(2) { reportUseCase.report(commentId, user().id, null) }

        // then
        val stored =
            jdbcTemplate.queryForObject(
                "select reason from comment_reports where comment_id = ? and reason is not null",
                String::class.java,
                commentId,
            )
        assertEquals(reason, stored)
        assertTrue(list(target, user()).blinded)
        val reported =
            moderationUseCase.findReported(OffsetPageRequest.of(0, 50)).items.first { it.commentId == commentId }
        assertEquals(listOf(reason), reported.reasons)
    }

    private fun list(
        target: String,
        viewer: User,
    ) = commentUseCase
        .findComments(
            ContentCommentTarget(ContentTargetType.ARTICLE, target),
            ContentCommentViewer(viewer.id),
            OffsetPageRequest.of(0, 20),
            false,
        ).items
        .single()

    private fun comment(
        writer: User,
        target: String,
    ): Long =
        commentUseCase
            .create(
                CreateContentCommentCommand(
                    userId = writer.id,
                    targetType = ContentTargetType.ARTICLE,
                    targetKey = target,
                    targetTitle = "제목 $target",
                    targetPath = "/contents/$target",
                    contentMarkdown = "마이에스큐엘 댓글",
                    parentId = null,
                ),
            ).id

    private fun user(): User {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        return userJpaRepository.save(User.of(email = "crm$token@idolglow.test", nickname = "m$token"))
    }

    private fun key(): String = UUID.randomUUID().toString().take(12)
}
