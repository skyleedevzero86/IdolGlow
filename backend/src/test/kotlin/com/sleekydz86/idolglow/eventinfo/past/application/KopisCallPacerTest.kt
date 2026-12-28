package com.sleekydz86.idolglow.eventinfo.past.application

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Duration

@DisplayName("KOPIS 호출 간격")
class KopisCallPacerTest {
    private var now = 0L
    private val waits = mutableListOf<Duration>()
    private val pacer =
        KopisCallPacer(
            nanoTime = { now },
            sleep = {
                waits += it
                now += it.toNanos()
            },
        )

    @DisplayName("시작하고 처음 부를 때도 2초를 기다린다")
    @Test
    fun waitsBeforeFirstCall() {
        // given
        // when
        pacer.awaitTurn()

        // then
        assertEquals(listOf(Duration.ofSeconds(2)), waits)
    }

    @DisplayName("앞 호출이 끝나고 1.999초면 0.001초를 더 기다리고 2초면 바로 부른다")
    @Test
    fun waitsOnlyRemainingTime() {
        // given
        now = Duration.ofSeconds(10).toNanos()
        pacer.markFinished()

        // when
        now += Duration.ofMillis(1_999).toNanos()
        pacer.awaitTurn()
        val waitedAtBoundary = waits.toList()
        pacer.markFinished()
        now += Duration.ofSeconds(2).toNanos()
        pacer.awaitTurn()

        // then
        assertEquals(listOf(Duration.ofMillis(1)), waitedAtBoundary)
        assertEquals(waitedAtBoundary, waits)
    }
}
