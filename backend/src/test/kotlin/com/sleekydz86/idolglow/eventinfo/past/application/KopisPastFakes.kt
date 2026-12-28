package com.sleekydz86.idolglow.eventinfo.past.application

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastSourcePort
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastStorePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisDailyUsage
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastFailure
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastPagePlan
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastPerformance
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import java.time.LocalDate
import java.time.YearMonth

class FakeKopisPastSource(
    private val rowsByMonth: Map<YearMonth, Int>,
) : KopisPastSourcePort {
    val calls = mutableListOf<Pair<YearMonth, Int>>()
    val failure = KopisPastErrorDetail(KopisPastErrorAnalysis.EXTRACTED, "호출 제한", httpStatus = 429, errorCode = "22")
    var failAt: Pair<YearMonth, Int>? = null
    var onCall: () -> Unit = {}

    override fun read(
        month: YearMonth,
        page: Int,
    ): List<KopisPastRow> {
        calls += month to page
        onCall()
        if (failAt == month to page) throw KopisPastReadException(failure)
        val total = rowsByMonth[month] ?: 0
        val from = (page - 1) * KopisPastSegment.PAGE_SIZE
        return (from until minOf(from + KopisPastSegment.PAGE_SIZE, total)).map { pastRow("$month-$it") }
    }
}

class FakeKopisPastStore : KopisPastStorePort {
    val segments = sortedMapOf<YearMonth, KopisPastSegment>()
    val performances = mutableMapOf<String, KopisPastPerformance>()
    val usage = mutableMapOf<LocalDate, Int>()
    val failures = mutableListOf<KopisPastFailure>()
    var failsToRecord = false
    var failsToSave = false

    override fun prepareSegments(months: List<YearMonth>): List<KopisPastSegment> {
        months.forEach { segments.putIfAbsent(it, KopisPastSegment(it)) }
        return findSegments()
    }

    override fun findSegments(): List<KopisPastSegment> = segments.values.toList()

    override fun saveState(segment: KopisPastSegment): KopisPastSegment = segment.also { segments[it.month] = it }

    override fun savePage(
        segment: KopisPastSegment,
        rows: List<KopisPastRow>,
    ): KopisPastSegment {
        check(!failsToSave) { "저장소가 가득 찼습니다." }
        val plan = KopisPastPagePlan.of(rows, performances.mapValues { it.value.contentHash })
        val next = segment.savePage(plan.counts)
        (plan.inserts + plan.updates).forEach { performances[it.kopisId] = it }
        return saveState(next)
    }

    override fun countCall(
        date: LocalDate,
        dailyLimit: Int,
    ): Boolean {
        val canCall = usedCalls(date) < KopisDailyUsage.requireLimit(dailyLimit)
        if (canCall) usage.merge(date, 1, Int::plus)
        return canCall
    }

    override fun usedCalls(date: LocalDate): Int = usage[date] ?: 0

    override fun countPerformances(): Int = performances.size

    override fun recordFailure(failure: KopisPastFailure) {
        check(!failsToRecord) { "오류 기록 표에 쓰지 못했습니다." }
        failures += failure
    }
}

fun pastRow(
    id: String?,
    title: String? = "공연 $id",
): KopisPastRow = KopisPastRow(id, title, "공연장", "2024.01.01", "2024.01.31", "연극", "서울특별시")
