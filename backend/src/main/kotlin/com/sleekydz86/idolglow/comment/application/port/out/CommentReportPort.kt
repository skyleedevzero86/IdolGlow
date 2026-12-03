package com.sleekydz86.idolglow.comment.application.port.out

import com.sleekydz86.idolglow.comment.application.dto.ReportedCommentRow
import com.sleekydz86.idolglow.comment.domain.CommentReport
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetSlice

interface CommentReportPort {
    fun exists(
        commentId: Long,
        userId: Long,
    ): Boolean

    fun save(report: CommentReport)

    fun findReported(request: OffsetPageRequest): OffsetSlice<ReportedCommentRow>

    fun findReasons(commentIds: Collection<Long>): Map<Long, List<String>>

    fun findModerationQueue(limit: Int): List<ReportedCommentRow>
}
