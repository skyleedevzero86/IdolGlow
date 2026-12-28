package com.sleekydz86.idolglow.eventinfo.past.domain

import java.time.YearMonth

enum class KopisPastSegmentStatus(
    val label: String,
) {
    WAITING("대기"),
    RUNNING("받는 중"),
    COMPLETED("완료"),
    STOPPED_BY_FAILURE("멈춤: 실패"),
    STOPPED_BY_DAILY_LIMIT("멈춤: 하루 상한"),
}

data class KopisPastSegment(
    val month: YearMonth,
    val status: KopisPastSegmentStatus = KopisPastSegmentStatus.WAITING,
    val lastSavedPage: Int = 0,
    val counts: KopisPastCounts = KopisPastCounts(),
    val stopReason: String? = null,
) {
    val nextPage: Int
        get() = lastSavedPage + 1

    val isCompleted: Boolean
        get() = status == KopisPastSegmentStatus.COMPLETED

    fun start(previous: KopisPastSegment?): KopisPastSegment {
        check(!isCompleted) { "완료된 구간은 다시 받을 수 없습니다. month=$month" }
        check(previous == null || previous.isCompleted) {
            "앞 구간이 완료되지 않았습니다. month=$month previous=${previous?.month}"
        }
        return copy(status = KopisPastSegmentStatus.RUNNING, stopReason = null)
    }

    fun savePage(pageCounts: KopisPastCounts): KopisPastSegment {
        requireRunning()
        check(pageCounts.received <= PAGE_SIZE) { "한 쪽이 ${PAGE_SIZE}줄을 넘었습니다. received=${pageCounts.received}" }
        check(pageCounts.isBalanced) { "쪽 건수가 맞지 않습니다. month=$month page=$nextPage counts=$pageCounts" }
        val isLastPage = pageCounts.received < PAGE_SIZE
        return copy(
            status = if (isLastPage) KopisPastSegmentStatus.COMPLETED else KopisPastSegmentStatus.RUNNING,
            lastSavedPage = nextPage,
            counts = counts + pageCounts,
        )
    }

    fun stopByFailure(reason: String): KopisPastSegment {
        requireRunning()
        return copy(status = KopisPastSegmentStatus.STOPPED_BY_FAILURE, stopReason = KopisPastErrorDetail.cut(reason))
    }

    fun stopByDailyLimit(): KopisPastSegment {
        requireRunning()
        return copy(
            status = KopisPastSegmentStatus.STOPPED_BY_DAILY_LIMIT,
            stopReason = "하루 호출 상한에 닿았습니다. 다음 쪽=$nextPage",
        )
    }

    private fun requireRunning() {
        check(status == KopisPastSegmentStatus.RUNNING) { "받는 중인 구간이 아닙니다. month=$month status=$status" }
    }

    companion object {
        const val PAGE_SIZE: Int = 100
    }
}
