package com.sleekydz86.idolglow.archive.application

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.LocalDate

@DisplayName("안내 장소 열람 중복 막기")
class ArchivePlaceViewGuardTest {
    private val today: LocalDate = LocalDate.of(2026, 12, 20)

    @DisplayName("같은 날 같은 방문자·장소·언어는 처음 한 번만 참이다")
    @Test
    fun firstOnlyWithinDay() {
        // given
        val guard = ArchivePlaceViewGuard()

        // when
        val results =
            listOf(
                guard.firstToday("vid:a", 1, "en", today),
                guard.firstToday("vid:a", 1, "en", today),
                guard.firstToday("vid:a", 2, "en", today),
                guard.firstToday("vid:b", 1, "en", today),
            )

        // then
        assertEquals(listOf(true, false, true, true), results)
    }

    @DisplayName("날짜가 바뀌면 같은 방문자도 다시 센다")
    @Test
    fun resetsOnNextDay() {
        // given
        val guard = ArchivePlaceViewGuard()
        guard.firstToday("vid:a", 1, "en", today)

        // when
        val nextDay = guard.firstToday("vid:a", 1, "en", today.plusDays(1))

        // then
        assertEquals(true, nextDay)
    }

    @DisplayName("메모리 한도에 닿으면 더 세지 않는다")
    @Test
    fun stopsAtMemoryLimit() {
        // given
        val guard = ArchivePlaceViewGuard().apply { maxEntries = 2 }
        guard.firstToday("vid:a", 1, "en", today)
        guard.firstToday("vid:b", 1, "en", today)

        // when
        val third = guard.firstToday("vid:c", 1, "en", today)

        // then
        assertEquals(false, third)
    }
}
