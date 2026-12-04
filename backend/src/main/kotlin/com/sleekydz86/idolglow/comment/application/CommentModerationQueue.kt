package com.sleekydz86.idolglow.comment.application

import com.sleekydz86.idolglow.comment.application.port.out.CommentReportPort
import com.sleekydz86.idolglow.comment.application.port.out.ContentCommentPort
import com.sleekydz86.idolglow.comment.domain.ContentComment
import com.sleekydz86.idolglow.ops.application.ReportCounts
import com.sleekydz86.idolglow.ops.application.ReportedContentQueue
import com.sleekydz86.idolglow.ops.application.ReportedContentView
import org.springframework.stereotype.Component

@Component
class CommentModerationQueue(
    private val commentReportPort: CommentReportPort,
    private val contentCommentPort: ContentCommentPort,
) : ReportedContentQueue {
    override val type: String = CommentModerationChangeHandler.TYPE

    override fun reported(limit: Int): List<ReportedContentView> {
        val rows = commentReportPort.findModerationQueue(limit)
        val ids = rows.map { it.commentId }
        val comments = contentCommentPort.findAllByIds(ids).associateBy { it.id }
        val reasons = commentReportPort.findReasons(ids)
        return rows.mapNotNull { row ->
            comments[row.commentId]?.let { comment ->
                ReportedContentView.of(
                    targetType = TARGET_TYPE,
                    targetId = comment.id,
                    title = comment.targetTitle,
                    body = comment.contentMarkdown,
                    counts =
                        ReportCounts(
                            reportCount = comment.reportCount,
                            reasons = reasons[comment.id].orEmpty(),
                            blinded = comment.blinded,
                            autoBlinded = isAutoBlinded(comment),
                            lastReportedAt = row.lastReportedAt,
                        ),
                )
            }
        }
    }

    private fun isAutoBlinded(comment: ContentComment): Boolean =
        comment.blinded && comment.reportCount >= ContentComment.AUTO_BLIND_REPORT_COUNT

    companion object {
        const val TARGET_TYPE: String = "COMMENT"
    }
}
