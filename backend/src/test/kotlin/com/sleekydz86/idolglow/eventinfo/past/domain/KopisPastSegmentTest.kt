package com.sleekydz86.idolglow.eventinfo.past.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.junit.jupiter.params.provider.ValueSource
import java.time.YearMonth

@DisplayName("KOPIS 지난 공연 구간 상태")
class KopisPastSegmentTest {
    private val waiting = KopisPastSegment(YearMonth.of(2024, 2))
    private val fullPage = KopisPastCounts(received = 100, created = 100)

    @DisplayName("100줄이면 이어서 받고 99줄이면 완료한다")
    @Test
    fun completesOnShortPage() {
        // given
        val running = waiting.start(null)

        // when
        val afterFull = running.savePage(fullPage)
        val afterShort = afterFull.savePage(KopisPastCounts(received = 99, created = 98, rejected = 1))

        // then
        assertEquals(KopisPastSegmentStatus.RUNNING, afterFull.status)
        assertEquals(KopisPastSegmentStatus.COMPLETED, afterShort.status)
        assertEquals(2, afterShort.lastSavedPage)
        assertEquals(KopisPastCounts(received = 199, created = 198, rejected = 1), afterShort.counts)
    }

    @DisplayName("101줄이거나 건수가 맞지 않는 쪽은 저장하지 않는다")
    @Test
    fun rejectsInvalidPage() {
        // given
        val running = waiting.start(null)

        // when
        // then
        assertThrows<IllegalStateException> { running.savePage(KopisPastCounts(received = 101, created = 101)) }
        assertThrows<IllegalStateException> { running.savePage(KopisPastCounts(received = 10, created = 9)) }
    }

    @DisplayName("완료된 구간은 다시 시작할 수 없다")
    @Test
    fun completedCannotRestart() {
        // given
        val completed = waiting.start(null).savePage(KopisPastCounts())

        // when
        // then
        assertThrows<IllegalStateException> { completed.start(null) }
    }

    @DisplayName("앞 구간이 완료되지 않았으면 시작할 수 없다")
    @Test
    fun previousMustBeCompleted() {
        // given
        val previous = KopisPastSegment(YearMonth.of(2024, 1)).start(null)

        // when
        // then
        assertThrows<IllegalStateException> { waiting.start(previous) }
        assertEquals(KopisPastSegmentStatus.RUNNING, waiting.start(previous.savePage(KopisPastCounts())).status)
    }

    @DisplayName("받는 중이 아니면 쪽 저장과 멈춤을 거절한다")
    @ParameterizedTest
    @EnumSource(KopisPastSegmentStatus::class, mode = EnumSource.Mode.EXCLUDE, names = ["RUNNING"])
    fun onlyRunningCanChange(status: KopisPastSegmentStatus) {
        // given
        val segment = waiting.copy(status = status)

        // when
        // then
        assertThrows<IllegalStateException> { segment.savePage(fullPage) }
        assertThrows<IllegalStateException> { segment.stopByFailure("이유") }
        assertThrows<IllegalStateException> { segment.stopByDailyLimit() }
    }

    @DisplayName("멈춘 구간은 저장이 끝난 쪽 다음부터 다시 시작하고 이유를 지운다")
    @Test
    fun restartsFromNextPage() {
        // given
        val stopped = waiting.start(null).savePage(fullPage).stopByFailure("가".repeat(501))

        // when
        val restarted = stopped.start(null)

        // then
        assertEquals(500, stopped.stopReason!!.length)
        assertEquals(2, restarted.nextPage)
        assertNull(restarted.stopReason)
    }

    @DisplayName("하루 상한은 1부터 300까지만 정할 수 있다")
    @ParameterizedTest
    @ValueSource(ints = [0, 301])
    fun rejectsLimitOutsideRange(limit: Int) {
        // given
        // when
        // then
        assertThrows<IllegalArgumentException> { KopisDailyUsage.requireLimit(limit) }
        assertEquals(listOf(1, 300), listOf(1, 300).map(KopisDailyUsage::requireLimit))
    }
}
