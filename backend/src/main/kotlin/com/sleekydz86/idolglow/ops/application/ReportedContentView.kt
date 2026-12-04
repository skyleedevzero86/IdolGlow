package com.sleekydz86.idolglow.ops.application

import java.time.LocalDateTime

data class ReportedContentView(
    val targetType: String,
    val targetId: Long,
    val title: String,
    val body: String,
    val bodyTruncated: Boolean,
    val reportCount: Long,
    val reportReasons: List<String>,
    val blinded: Boolean,
    val autoBlinded: Boolean,
    val lastReportedAt: LocalDateTime?,
    val openRequestId: Long? = null,
) {
    companion object {
        const val BODY_MAX_CODE_POINTS: Int = 2000
        const val QUEUE_LIMIT: Int = 50

        val QUEUE_ORDER: Comparator<ReportedContentView> =
            compareByDescending<ReportedContentView> { it.autoBlinded }
                .thenByDescending { it.reportCount }
                .thenByDescending(nullsFirst()) { it.lastReportedAt }
                .thenByDescending { it.targetId }

        fun of(
            targetType: String,
            targetId: Long,
            title: String,
            body: String,
            counts: ReportCounts,
        ): ReportedContentView {
            val clipped = clip(body)
            return ReportedContentView(
                targetType = targetType,
                targetId = targetId,
                title = title,
                body = clipped,
                bodyTruncated = clipped.length < body.length,
                reportCount = counts.reportCount,
                reportReasons = counts.reasons,
                blinded = counts.blinded,
                autoBlinded = counts.autoBlinded,
                lastReportedAt = counts.lastReportedAt,
            )
        }

        private fun clip(body: String): String {
            if (body.codePointCount(0, body.length) <= BODY_MAX_CODE_POINTS) return body
            return body.substring(0, body.offsetByCodePoints(0, BODY_MAX_CODE_POINTS))
        }
    }
}

data class ReportCounts(
    val reportCount: Long,
    val reasons: List<String>,
    val blinded: Boolean,
    val autoBlinded: Boolean,
    val lastReportedAt: LocalDateTime?,
)

interface ReportedContentQueue {
    val type: String

    fun reported(limit: Int): List<ReportedContentView>
}
