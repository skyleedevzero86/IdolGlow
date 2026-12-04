package com.sleekydz86.idolglow.comment.adapter.graphql

import com.sleekydz86.idolglow.comment.application.dto.AdminCommentModerationResult
import com.sleekydz86.idolglow.comment.application.dto.AdminCommentReportResult
import com.sleekydz86.idolglow.comment.application.dto.CommentReactionResult
import com.sleekydz86.idolglow.comment.application.dto.CommentReportResult
import com.sleekydz86.idolglow.global.support.OffsetPageResult

data class CommentReactionGraphQlResponse(
    val commentId: String,
    val reaction: String,
    val likeCount: Long,
    val dislikeCount: Long,
) {
    companion object {
        fun from(result: CommentReactionResult): CommentReactionGraphQlResponse =
            CommentReactionGraphQlResponse(
                commentId = result.commentId.toString(),
                reaction = result.reaction,
                likeCount = result.likeCount,
                dislikeCount = result.dislikeCount,
            )
    }
}

data class CommentReportGraphQlResponse(
    val commentId: String,
    val reportCount: Long,
    val blinded: Boolean,
) {
    companion object {
        fun from(result: CommentReportResult): CommentReportGraphQlResponse =
            CommentReportGraphQlResponse(result.commentId.toString(), result.reportCount, result.blinded)
    }
}

data class AdminCommentModerationGraphQlResponse(
    val commentId: String,
    val blinded: Boolean,
    val reportCount: Long,
) {
    companion object {
        fun from(result: AdminCommentModerationResult): AdminCommentModerationGraphQlResponse =
            AdminCommentModerationGraphQlResponse(result.commentId.toString(), result.blinded, result.reportCount)
    }
}

data class AdminCommentReportGraphQlResponse(
    val commentId: String,
    val targetType: String,
    val targetKey: String,
    val targetTitle: String,
    val targetPath: String?,
    val authorId: String,
    val authorName: String?,
    val contentMarkdown: String,
    val reportCount: Long,
    val blinded: Boolean,
    val deleted: Boolean,
    val lastReportedAt: String,
    val reasons: List<String>,
) {
    companion object {
        fun from(result: AdminCommentReportResult): AdminCommentReportGraphQlResponse =
            AdminCommentReportGraphQlResponse(
                commentId = result.commentId.toString(),
                targetType = result.targetType,
                targetKey = result.targetKey,
                targetTitle = result.targetTitle,
                targetPath = result.targetPath,
                authorId = result.authorId.toString(),
                authorName = result.authorName,
                contentMarkdown = result.contentMarkdown,
                reportCount = result.reportCount,
                blinded = result.blinded,
                deleted = result.deleted,
                lastReportedAt = result.lastReportedAt.toString(),
                reasons = result.reasons,
            )
    }
}

data class AdminCommentReportPageGraphQlResponse(
    val items: List<AdminCommentReportGraphQlResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
) {
    companion object {
        fun from(result: OffsetPageResult<AdminCommentReportResult>): AdminCommentReportPageGraphQlResponse =
            AdminCommentReportPageGraphQlResponse(
                items = result.items.map(AdminCommentReportGraphQlResponse::from),
                page = result.page,
                size = result.size,
                totalElements = result.totalElements,
                totalPages = result.totalPages,
            )
    }
}
