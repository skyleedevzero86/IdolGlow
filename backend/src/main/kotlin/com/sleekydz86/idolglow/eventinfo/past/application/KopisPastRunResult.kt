package com.sleekydz86.idolglow.eventinfo.past.application

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus

enum class KopisPastRunMode {
    START,
    RESUME,
}

sealed interface KopisPastRunResult {
    val isExpected: Boolean
        get() = this is Completed || this is Stopped && segment.status == KopisPastSegmentStatus.STOPPED_BY_DAILY_LIMIT

    data object Completed : KopisPastRunResult

    data object AlreadyRunning : KopisPastRunResult

    data class Stopped(
        val segment: KopisPastSegment,
    ) : KopisPastRunResult

    data class Refused(
        val reason: String,
    ) : KopisPastRunResult
}
