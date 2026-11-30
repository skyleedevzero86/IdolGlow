package com.sleekydz86.idolglow.comment.application.dto

import com.sleekydz86.idolglow.comment.domain.CommentReaction
import java.time.LocalDateTime

data class CommentReactionSummary(
    val likeCount: Long,
    val dislikeCount: Long,
    val myReaction: CommentReaction,
) {
    companion object {
        val EMPTY = CommentReactionSummary(likeCount = 0L, dislikeCount = 0L, myReaction = CommentReaction.NONE)
    }
}

data class CommentReactionResult(
    val commentId: Long,
    val reaction: String,
    val likeCount: Long,
    val dislikeCount: Long,
)

data class CommentReportResult(
    val commentId: Long,
    val reportCount: Long,
    val blinded: Boolean,
)

data class ReportedCommentRow(
    val commentId: Long,
    val lastReportedAt: LocalDateTime,
)

data class AdminCommentReportResult(
    val commentId: Long,
    val targetType: String,
    val targetKey: String,
    val targetTitle: String,
    val targetPath: String?,
    val authorId: Long,
    val authorName: String?,
    val contentMarkdown: String,
    val reportCount: Long,
    val blinded: Boolean,
    val deleted: Boolean,
    val lastReportedAt: LocalDateTime,
    val reasons: List<String>,
)

data class AdminCommentModerationResult(
    val commentId: Long,
    val blinded: Boolean,
    val reportCount: Long,
)
