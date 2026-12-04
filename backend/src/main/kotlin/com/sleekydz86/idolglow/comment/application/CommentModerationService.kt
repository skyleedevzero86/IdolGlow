package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.AdminCommentModerationResult
import com.sleekydz86.idolglow.comment.application.dto.AdminCommentReportResult
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentModerationUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReportPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentAuthorPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetPageResult
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional
class CommentModerationService(
    private val contentCommentPort: ContentCommentPort,
    private val commentReportPort: CommentReportPort,
    private val contentCommentAuthorPort: ContentCommentAuthorPort,
) : CommentModerationUseCase {
    @Transactional(readOnly = true)
    override fun findReported(request: OffsetPageRequest): OffsetPageResult<AdminCommentReportResult> {
        val normalized = OffsetPageRequest.of(request.page, request.size)
        val slice = commentReportPort.findReported(normalized)
        val ids = slice.items.map { it.commentId }
        val comments = contentCommentPort.findAllByIds(ids).associateBy { it.id }
        val reasons = commentReportPort.findReasons(ids)
        val nicknames = contentCommentAuthorPort.findNicknames(comments.values.map { it.userId }.toSet())
        val items =
            slice.items.mapNotNull { row ->
                comments[row.commentId]?.let { comment ->
                    toResult(comment, nicknames[comment.userId], row.lastReportedAt, reasons[comment.id].orEmpty())
                }
            }
        return OffsetPageResult.of(items, normalized, slice.totalElements)
    }

    override fun blind(commentId: Long): AdminCommentModerationResult {
        val comment = lockComment(commentId)
        comment.blind(LocalDateTime.now())
        return moderationResult(contentCommentPort.save(comment))
    }

    override fun unblind(commentId: Long): AdminCommentModerationResult {
        val comment = lockComment(commentId)
        comment.unblind()
        return moderationResult(contentCommentPort.save(comment))
    }

    private fun lockComment(commentId: Long): ContentComment =
        contentCommentPort.findByIdForUpdate(commentId)
            ?: throw CustomException(ContentCommentExceptionType.COMMENT_NOT_FOUND)

    private fun moderationResult(comment: ContentComment): AdminCommentModerationResult =
        AdminCommentModerationResult(
            commentId = comment.id,
            blinded = comment.blinded,
            reportCount = comment.reportCount,
        )

    private fun toResult(
        comment: ContentComment,
        authorName: String?,
        lastReportedAt: LocalDateTime,
        reasons: List<String>,
    ): AdminCommentReportResult =
        AdminCommentReportResult(
            commentId = comment.id,
            targetType = comment.targetType.name,
            targetKey = comment.targetKey,
            targetTitle = comment.targetTitle,
            targetPath = comment.targetPath,
            authorId = comment.userId,
            authorName = authorName,
            contentMarkdown = comment.contentMarkdown,
            reportCount = comment.reportCount,
            blinded = comment.blinded,
            deleted = comment.isDeleted(),
            lastReportedAt = lastReportedAt,
            reasons = reasons,
        )
}
