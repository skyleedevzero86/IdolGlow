package com.sleekydz86.idolglow.eventinfo.past.application

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastRunLockPort
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorAnalysis
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastErrorDetail
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastFailure
import com.sleekydz86.idolglow.eventinfo.past.domain.KopisPastSegmentStatus
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertInstanceOf
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@DisplayName("KOPIS 지난 공연 나눠 받기")
class KopisPastCollectorTest {
    private val january = YearMonth.of(2024, 1)
    private val february = YearMonth.of(2024, 2)
    private val today = LocalDate.of(2026, 12, 28)
    private val store = FakeKopisPastStore()
    private var now = Instant.parse("2026-12-28T03:00:00Z")
    private var held = 0
    private var nanos = 0L
    private var released = 0

    @DisplayName("한 달의 줄 수에 맞는 쪽까지만 부르고 완료한다")
    @ParameterizedTest(name = "{0}줄이면 {1}번 부른다")
    @CsvSource("0,1", "99,1", "100,2", "101,2", "200,3", "201,3", "237,3", "3100,32")
    fun stopsAfterShortPage(
        rows: Int,
        expectedCalls: Int,
    ) {
        // given
        val source = FakeKopisPastSource(mapOf(january to rows))

        // when
        val result = collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        val segment = store.segments.getValue(january)
        assertEquals(KopisPastRunResult.Completed, result)
        assertEquals((1..expectedCalls).map { january to it }, source.calls)
        assertEquals(KopisPastSegmentStatus.COMPLETED, segment.status)
        assertEquals(listOf(rows, rows), listOf(segment.counts.received, store.performances.size))
        assertEquals(expectedCalls, store.usedCalls(today))
    }

    @DisplayName("실패하면 다시 부르지 않고 멈추며 이어 받으면 실패한 쪽부터 받는다")
    @Test
    fun resumesFromFailedPage() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 250, february to 10))
        source.failAt = january to 3

        // when
        val stopped = collector(source).collect(listOf(january, february), KopisPastRunMode.START)
        val stoppedSegment = store.segments.getValue(january)
        val callsUntilStop = source.calls.toList()
        source.failAt = null
        val resumed = collector(source).collect(listOf(january, february), KopisPastRunMode.RESUME)

        // then
        assertInstanceOf(KopisPastRunResult.Stopped::class.java, stopped)
        assertEquals(listOf(january to 1, january to 2, january to 3), callsUntilStop)
        assertEquals(KopisPastSegmentStatus.STOPPED_BY_FAILURE, stoppedSegment.status)
        assertEquals(listOf(2, 200), listOf(stoppedSegment.lastSavedPage, stoppedSegment.counts.received))
        assertEquals("3쪽 실패. HTTP=429 KOPIS코드=22 호출 제한", stoppedSegment.stopReason)
        assertEquals(listOf(KopisPastFailure(now, january, 3, 2, source.failure)), store.failures)
        assertEquals(KopisPastRunResult.Completed, resumed)
        assertEquals(listOf(january to 3, february to 1), source.calls.drop(3))
        assertEquals(listOf(260, 5), listOf(store.performances.size, store.usedCalls(today)))
        assertEquals(listOf(2, 2), listOf(held, released))
    }

    @DisplayName("오류를 기록하지 못해도 원래 오류와 진행 위치를 남기고 이어 받을 수 있다")
    @Test
    fun keepsProgressWhenRecordFails() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 250))
        source.failAt = january to 3
        store.failsToRecord = true

        // when
        collector(source).collect(listOf(january), KopisPastRunMode.START)
        val stopped = store.segments.getValue(january)
        source.failAt = null
        val resumed = collector(source).collect(listOf(january), KopisPastRunMode.RESUME)

        // then
        val reason = "3쪽 실패. [오류 기록 실패 IllegalStateException] HTTP=429 KOPIS코드=22 호출 제한"
        assertEquals(listOf(2, 200), listOf(stopped.lastSavedPage, stopped.counts.received))
        assertEquals(reason, stopped.stopReason)
        assertEquals(KopisPastRunResult.Completed, resumed)
        assertEquals(listOf(1, 2, 3, 3), source.calls.map { it.second })
        assertEquals(250, store.performances.size)
    }

    @DisplayName("저장에 실패하면 응답 없음이 아니라 저장 실패로 원인과 함께 기록한다")
    @Test
    fun recordsSaveFailure() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 5))
        store.failsToSave = true

        // when
        collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        val message = "저장 실패 IllegalStateException: 저장소가 가득 찼습니다."
        val detail = KopisPastErrorDetail(KopisPastErrorAnalysis.SAVE_FAILED, message)
        assertEquals(listOf(KopisPastFailure(now, january, 1, 0, detail)), store.failures)
        assertEquals(0, store.segments.getValue(january).lastSavedPage)
    }

    @DisplayName("응답이 오래 걸려도 앞 호출이 끝난 뒤 2초를 쉬고 다음을 부른다")
    @Test
    fun restsBetweenCalls() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 250))
        val calledAt = mutableListOf<Long>()
        source.onCall = {
            calledAt += nanos
            nanos += Duration.ofSeconds(5).toNanos()
        }

        // when
        collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        assertEquals(listOf(2L, 9L, 16L), calledAt.map { Duration.ofNanos(it).toSeconds() })
    }

    @DisplayName("299번을 썼으면 한 번 더 부르고 300번에서 멈춘다")
    @Test
    fun stopsAtDailyLimit() {
        // given
        store.usage[today] = 299
        val source = FakeKopisPastSource(mapOf(january to 250))

        // when
        val result = collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        assertTrue(result.isExpected)
        assertEquals(listOf(january to 1), source.calls)
        assertEquals(300, store.usedCalls(today))
        assertEquals(KopisPastSegmentStatus.STOPPED_BY_DAILY_LIMIT, store.segments.getValue(january).status)
    }

    @DisplayName("한국 시간 자정이 지나면 새 날짜의 횟수를 쓴다")
    @Test
    fun usesNewDateAfterMidnight() {
        // given
        now = Instant.parse("2026-12-28T14:59:59Z")
        store.usage[today] = 299
        val source = FakeKopisPastSource(mapOf(january to 150))
        source.onCall = { now = Instant.parse("2026-12-28T15:00:00Z") }

        // when
        val result = collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        assertEquals(KopisPastRunResult.Completed, result)
        assertEquals(mapOf(today to 300, today.plusDays(1) to 1), store.usage)
    }

    @DisplayName("끝난 자료를 다시 이어 받으면 부르지도 저장하지도 않는다")
    @Test
    fun completedRunIsIdempotent() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 5))
        collector(source).collect(listOf(january), KopisPastRunMode.START)
        val before = store.segments.toMap()

        // when
        val result = collector(source).collect(listOf(january), KopisPastRunMode.RESUME)

        // then
        assertEquals(KopisPastRunResult.Completed, result)
        assertEquals(1, source.calls.size)
        assertEquals(before, store.segments.toMap())
    }

    @DisplayName("기록이 있는데 처음부터 시작하거나 기록이 없는데 이어 받으면 거절한다")
    @Test
    fun separatesStartAndResume() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 5))

        // when
        val resumeWithoutProgress = collector(source).collect(listOf(january), KopisPastRunMode.RESUME)
        val callsAfterRefusal = source.calls.size
        collector(source).collect(listOf(january), KopisPastRunMode.START)
        val startWithProgress = collector(source).collect(listOf(january), KopisPastRunMode.START)

        // then
        assertInstanceOf(KopisPastRunResult.Refused::class.java, resumeWithoutProgress)
        assertInstanceOf(KopisPastRunResult.Refused::class.java, startWithProgress)
        assertEquals(listOf(0, 1), listOf(callsAfterRefusal, source.calls.size))
    }

    @DisplayName("다른 프로그램이 받는 중이면 부르지 않고 끝낸다")
    @Test
    fun refusesWhenLocked() {
        // given
        val source = FakeKopisPastSource(mapOf(january to 5))
        val locked = collector(source, KopisPastRunLockPort { null })

        // when
        val result = locked.collect(listOf(january), KopisPastRunMode.START)

        // then
        assertEquals(KopisPastRunResult.AlreadyRunning, result)
        assertEquals(0, source.calls.size + store.segments.size)
    }

    private fun collector(
        source: FakeKopisPastSource,
        lock: KopisPastRunLockPort = countingLock(),
    ): KopisPastCollector {
        val pacer = KopisCallPacer(nanoTime = { nanos }, sleep = { wait: Duration -> nanos += wait.toNanos() })
        return KopisPastCollector(source, store, lock, pacer, movingClock(), dailyLimit = 300)
    }

    private fun countingLock(): KopisPastRunLockPort =
        KopisPastRunLockPort {
            held += 1
            AutoCloseable { released += 1 }
        }

    private fun movingClock(): Clock =
        object : Clock() {
            override fun getZone(): ZoneId = ZoneId.of("Asia/Seoul")

            override fun withZone(zone: ZoneId): Clock = this

            override fun instant(): Instant = now
        }
}
