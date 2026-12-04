package com.sleekydz86.idolglow.comment.domain

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint

@Entity
@Table(
    name = "comment_reports",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_comment_reports_comment_user", columnNames = ["comment_id", "user_id"]),
    ],
)
class CommentReport(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "comment_id", nullable = false)
    val commentId: Long,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @Column(length = REASON_MAX_LENGTH)
    val reason: String? = null,
) : BaseEntity() {
    companion object {
        const val REASON_MAX_LENGTH = 200

        fun normalizeReason(raw: String?): String? = raw?.trim()?.takeIf { it.isNotEmpty() }

        fun isReasonTooLong(reason: String?): Boolean =
            reason != null && reason.codePointCount(0, reason.length) > REASON_MAX_LENGTH
    }
}
