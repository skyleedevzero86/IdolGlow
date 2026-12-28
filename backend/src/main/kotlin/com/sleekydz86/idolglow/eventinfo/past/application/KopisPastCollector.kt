package com.sleekydz86.idolglow.eventinfo.past.application

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastReadException
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastRunLockPort
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastSourcePort
import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastStorePort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisDailyUsage
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastFailure
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastRow
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegment
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import java.time.Clock
import java.time.LocalDate
import java.time.YearMonth

class KopisPastCollector(
    private val source: KopisPastSourcePort,
    private val store: KopisPastStorePort,
    private val runLock: KopisPastRunLockPort,
    private val pacer: KopisCallPacer,
    private val clock: Clock,
    private val dailyLimit: Int,
) {
    init {
        KopisDailyUsage.requireLimit(dailyLimit)
    }

    fun collect(
        months: List<YearMonth>,
        mode: KopisPastRunMode,
    ): KopisPastRunResult {
        val lease = runLock.tryAcquire() ?: return KopisPastRunResult.AlreadyRunning
        return lease.use {
            val segments = store.prepareSegments(months)
            refusalOf(segments, mode)?.let(KopisPastRunResult::Refused) ?: collectSegments(segments)
        }
    }

    private fun refusalOf(
        segments: List<KopisPastSegment>,
        mode: KopisPastRunMode,
    ): String? {
        val hasProgress = segments.any { it.status != KopisPastSegmentStatus.WAITING }
        return when {
            mode == KopisPastRunMode.START && hasProgress -> "이미 받던 기록이 있습니다. resume 으로 이어 받으세요."
            mode == KopisPastRunMode.RESUME && !hasProgress -> "이어 받을 기록이 없습니다. start 로 처음부터 받으세요."
            else -> null
        }
    }

    private fun collectSegments(segments: List<KopisPastSegment>): KopisPastRunResult {
        var previous: KopisPastSegment? = null
        for (segment in segments) {
            val finished = if (segment.isCompleted) segment else collectSegment(segment.start(previous))
            if (!finished.isCompleted) return KopisPastRunResult.Stopped(finished)
            previous = finished
        }
        return KopisPastRunResult.Completed
    }

    private fun collectSegment(started: KopisPastSegment): KopisPastSegment {
        var current = store.saveState(started)
        while (current.status == KopisPastSegmentStatus.RUNNING) {
            current = collectPage(current)
        }
        return current
    }

    private fun collectPage(segment: KopisPastSegment): KopisPastSegment {
        pacer.awaitTurn()
        if (!store.countCall(LocalDate.now(clock), dailyLimit)) return store.saveState(segment.stopByDailyLimit())
        return runCatching { store.savePage(segment, readPage(segment)) }
            .getOrElse { error -> stopByFailure(segment, error) }
    }

    private fun stopByFailure(
        segment: KopisPastSegment,
        error: Throwable,
    ): KopisPastSegment {
        val detail = detailOf(error)
        val recordError = runCatching { store.recordFailure(failureOf(segment, detail)) }.exceptionOrNull()
        val note = recordError?.let { " [오류 기록 실패 ${it::class.simpleName}]" }.orEmpty()
        val reason = "${segment.nextPage}쪽 실패.$note ${detail.describe()}"
        return runCatching { store.saveState(segment.stopByFailure(reason)) }
            .getOrElse { saveError -> throw saveError.apply { addSuppressed(error) } }
    }

    private fun readPage(segment: KopisPastSegment): List<KopisPastRow> =
        try {
            source.read(segment.month, segment.nextPage)
        } finally {
            pacer.markFinished()
        }

    private fun failureOf(
        segment: KopisPastSegment,
        detail: KopisPastErrorDetail,
    ): KopisPastFailure =
        KopisPastFailure(clock.instant(), segment.month, segment.nextPage, segment.lastSavedPage, detail)

    private fun detailOf(error: Throwable): KopisPastErrorDetail =
        (error as? KopisPastReadException)?.detail
            ?: KopisPastErrorDetail(
                analysis = KopisPastErrorAnalysis.SAVE_FAILED,
                message = KopisPastErrorDetail.cut("저장 실패 ${error::class.simpleName}: ${error.message}"),
            )
}
