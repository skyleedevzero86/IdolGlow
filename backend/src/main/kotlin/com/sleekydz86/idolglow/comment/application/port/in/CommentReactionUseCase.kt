package com.sleekydz86.idolglow.comment.application.port.`in`

import com.sleekydz86.idolglow.comment.application.dto.AdminCommentModerationResult
import com.sleekydz86.idolglow.comment.application.dto.AdminCommentReportResult
import com.sleekydz86.idolglow.comment.application.dto.CommentReactionResult
import com.sleekydz86.idolglow.comment.application.dto.CommentReportResult
import com.sleekydz86.idolglow.comment.domain.CommentReaction
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult

interface CommentReactionUseCase {
    fun react(
        commentId: Long,
        userId: Long,
        reaction: CommentReaction,
    ): CommentReactionResult

    fun withdrawLike(
        commentId: Long,
        userId: Long,
    ): CommentReactionResult
}

interface CommentReportUseCase {
    fun report(
        commentId: Long,
        userId: Long,
        reason: String?,
    ): CommentReportResult
}

interface CommentModerationUseCase {
    fun findReported(request: OffsetPageRequest): OffsetPageResult<AdminCommentReportResult>

    fun blind(commentId: Long): AdminCommentModerationResult

    fun unblind(commentId: Long): AdminCommentModerationResult
}
