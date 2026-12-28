package com.sleekydz86.idolglow.eventinfo.past.application.port.out

import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastFailure
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import java.time.LocalDate
import java.time.YearMonth

interface KopisPastStorePort {
    fun prepareSegments(months: List<YearMonth>): List<KopisPastSegment>

    fun findSegments(): List<KopisPastSegment>

    fun saveState(segment: KopisPastSegment): KopisPastSegment

    fun savePage(
        segment: KopisPastSegment,
        rows: List<KopisPastRow>,
    ): KopisPastSegment

    fun countCall(
        date: LocalDate,
        dailyLimit: Int,
    ): Boolean

    fun usedCalls(date: LocalDate): Int

    fun countPerformances(): Int

    fun recordFailure(failure: KopisPastFailure)
}
