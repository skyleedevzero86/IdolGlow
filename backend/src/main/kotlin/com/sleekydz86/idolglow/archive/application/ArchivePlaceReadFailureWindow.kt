package com.sleekydz86.idolglow.archive.application

import java.time.Duration
import java.time.LocalDateTime

class ArchivePlaceReadFailureWindow(
    private val length: Duration,
) {
    private val samples = ArrayDeque<Sample>()

    fun failuresUntil(
        now: LocalDateTime,
        total: Double,
    ): Int {
        if (samples.isEmpty()) samples.add(Sample(now, 0.0))
        samples.add(Sample(now, total))
        val windowStart = now.minus(length)
        while (samples.size > 1 && !samples[1].at.isAfter(windowStart)) samples.removeFirst()
        return (total - samples.first().total).toInt()
    }

    fun restart(
        now: LocalDateTime,
        total: Double,
    ) {
        samples.clear()
        samples.add(Sample(now, total))
    }

    private data class Sample(
        val at: LocalDateTime,
        val total: Double,
    )
}
