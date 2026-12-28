package com.sleekydz86.idolglow.eventinfo.past.adapter.cli

import com.sleekydz86.idolglow.eventinfo.past.application.KopisPastRunResult
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastCounts
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment

object KopisPastReport {
    fun resultLine(result: KopisPastRunResult): String =
        when (result) {
            is KopisPastRunResult.Completed -> "모든 구간을 받았습니다."
            is KopisPastRunResult.AlreadyRunning -> "이미 받는 중인 프로그램이 있어 시작하지 않았습니다."
            is KopisPastRunResult.Refused -> "시작하지 않았습니다. ${result.reason}"
            is KopisPastRunResult.Stopped ->
                "멈췄습니다. month=${result.segment.month} 상태=${result.segment.status.label} " +
                    "이유=${result.segment.stopReason} 이어 받기=resume"
        }

    fun lines(
        segments: List<KopisPastSegment>,
        performanceCount: Int,
        usedCalls: Int,
    ): List<String> {
        val total = segments.fold(KopisPastCounts()) { sum, segment -> sum + segment.counts }
        val matched = total.isBalanced && total.created == performanceCount
        return segments.map(::segmentLine) +
            listOf(
                "합계 ${countText(total)}",
                "저장된 공연=$performanceCount 대조=${if (matched) "맞음" else "맞지 않음"} 오늘 호출=$usedCalls",
            )
    }

    private fun segmentLine(segment: KopisPastSegment): String {
        val reason = segment.stopReason?.let { " 이유=$it" }.orEmpty()
        return "${segment.month} ${segment.status.label} 저장한 쪽=${segment.lastSavedPage} " +
            countText(segment.counts) + reason
    }

    private fun countText(counts: KopisPastCounts): String =
        "받은 줄=${counts.received} 새로 저장=${counts.created} 이미 있음=${counts.existing} " +
            "내용 바뀜=${counts.changed} 저장 못 함=${counts.rejected}"
}
