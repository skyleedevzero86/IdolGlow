package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.dto.CommentReportResult
import com.sleekydz86.idolglow.comment.application.port.`in`.CommentReportUseCase
import com.sleekydz86.idolglow.comment.application.port.out.CommentReportPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.CommentReport
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.comment.ContentCommentExceptionType
import com.sleekydz86.idolglow.notification.application.AdminNotificationPublisher
import com.sleekydz86.idolglow.notification.application.event.AdminNotificationRequestedEvent
import com.sleekydz86.idolglow.notification.domain.NotificationType
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

@Service
@Transactional
class CommentReportService(
    private val contentCommentPort: ContentCommentPort,
    private val commentReportPort: CommentReportPort,
    private val adminNotificationPublisher: AdminNotificationPublisher,
) : CommentReportUseCase {
    override fun report(
        commentId: Long,
        userId: Long,
        reason: String?,
    ): CommentReportResult {
        val normalizedReason = normalizedReasonOf(reason)
        val comment = lockActiveComment(contentCommentPort, commentId)
        checkReportable(comment, userId)
        commentReportPort.save(CommentReport(commentId = commentId, userId = userId, reason = normalizedReason))
        val autoBlinded = comment.addReport(LocalDateTime.now())
        contentCommentPort.save(comment)
        if (autoBlinded) notifyAutoBlinded(comment)
        return CommentReportResult(commentId = commentId, reportCount = comment.reportCount, blinded = comment.blinded)
    }

    private fun normalizedReasonOf(reason: String?): String? {
        val normalized = CommentReport.normalizeReason(reason)
        if (CommentReport.isReasonTooLong(normalized)) {
            throw CustomException(ContentCommentExceptionType.REPORT_REASON_TOO_LONG)
        }
        return normalized
    }

    private fun checkReportable(
        comment: ContentComment,
        userId: Long,
    ) {
        if (comment.isOwnedBy(userId)) throw CustomException(ContentCommentExceptionType.SELF_REPORT)
        if (commentReportPort.exists(comment.id, userId)) {
            throw CustomException(ContentCommentExceptionType.ALREADY_REPORTED)
        }
    }

    private fun notifyAutoBlinded(comment: ContentComment) {
        adminNotificationPublisher.publish(
            AdminNotificationRequestedEvent(
                type = NotificationType.ADMIN_POST_AUTO_BLINDED,
                title = "댓글 자동 가림",
                message = "댓글이 신고 ${ContentComment.AUTO_BLIND_REPORT_COUNT}건으로 자동 가림 처리됐어요.",
                link = comment.targetPath?.let { "$it#comment-${comment.id}" } ?: ADMIN_COMMENT_REPORTS_LINK,
            ),
        )
    }

    companion object {
        const val ADMIN_COMMENT_REPORTS_LINK = "/admin/glow-community/reports?tab=comments"
    }
}
