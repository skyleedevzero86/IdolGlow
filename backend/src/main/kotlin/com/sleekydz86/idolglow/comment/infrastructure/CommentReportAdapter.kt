package com.sleekydz86.idolglow.comment.infrastructure

import com.sleekydz86.idolglow.comment.application.dto.ReportedCommentRow
import com.sleekydz86.idolglow.comment.application.port.out.CommentReportPort
import com.sleekydz86.idolglow.comment.domain.CommentReport
import com.sleekydz86.idolglow.global.support.OffsetPageRequest
import com.sleekydz86.idolglow.global.support.OffsetSlice
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.stereotype.Component

@Component
class CommentReportAdapter(
    private val commentReportJpaRepository: CommentReportJpaRepository,
    private val jdbcTemplate: JdbcTemplate,
) : CommentReportPort {
    override fun exists(
        commentId: Long,
        userId: Long,
    ): Boolean = commentReportJpaRepository.existsByCommentIdAndUserId(commentId, userId)

    override fun save(report: CommentReport) {
        commentReportJpaRepository.saveAndFlush(report)
    }

    override fun findReported(request: OffsetPageRequest): OffsetSlice<ReportedCommentRow> {
        val total = jdbcTemplate.queryForObject(COUNT_SQL, Long::class.java) ?: 0L
        if (total == 0L) return OffsetSlice(emptyList(), 0L)
        val rows =
            jdbcTemplate.query(
                PAGE_SQL,
                { rs, _ ->
                    ReportedCommentRow(rs.getLong("comment_id"), rs.getTimestamp("last_reported_at").toLocalDateTime())
                },
                request.size,
                request.page.toLong() * request.size,
            )
        return OffsetSlice(rows, total)
    }

    override fun findReasons(commentIds: Collection<Long>): Map<Long, List<String>> {
        if (commentIds.isEmpty()) return emptyMap()
        return commentReportJpaRepository
            .findAllByCommentIds(commentIds)
            .filter { it.reason != null }
            .groupBy({ it.commentId }, { it.reason.orEmpty() })
    }

    override fun findModerationQueue(limit: Int): List<ReportedCommentRow> =
        jdbcTemplate.query(
            QUEUE_SQL,
            { rs, _ ->
                ReportedCommentRow(rs.getLong("comment_id"), rs.getTimestamp("last_reported_at").toLocalDateTime())
            },
            limit,
        )

    companion object {
        private const val QUEUE_SQL =
            "SELECT c.id AS comment_id, MAX(r.created_at) AS last_reported_at " +
                "FROM content_comments c JOIN comment_reports r ON r.comment_id = c.id " +
                "WHERE c.deleted_at IS NULL " +
                "GROUP BY c.id, c.blinded, c.report_count " +
                "ORDER BY CASE WHEN c.blinded = TRUE AND c.report_count >= 3 THEN 1 ELSE 0 END DESC, " +
                "c.report_count DESC, last_reported_at DESC, c.id DESC LIMIT ?"
        private const val COUNT_SQL = "SELECT COUNT(DISTINCT comment_id) FROM comment_reports"
        private const val PAGE_SQL =
            "SELECT comment_id, MAX(created_at) AS last_reported_at FROM comment_reports " +
                "GROUP BY comment_id ORDER BY last_reported_at DESC, comment_id DESC LIMIT ? OFFSET ?"
    }
}
