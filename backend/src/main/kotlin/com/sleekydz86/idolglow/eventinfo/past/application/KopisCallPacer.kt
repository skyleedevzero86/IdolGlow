package com.sleekydz86.idolglow.eventinfo.past.application

import java.time.Duration

class KopisCallPacer(
    private val nanoTime: () -> Long = System::nanoTime,
    private val sleep: (Duration) -> Unit = { Thread.sleep(it) },
) {
    private var lastFinishedAt: Long = nanoTime()

    fun awaitTurn() {
        var remaining = remainingNanos()
        while (remaining > 0) {
            sleep(Duration.ofNanos(remaining))
            remaining = remainingNanos()
        }
    }

    fun markFinished() {
        lastFinishedAt = nanoTime()
    }

    private fun remainingNanos(): Long = INTERVAL.toNanos() - (nanoTime() - lastFinishedAt)

    companion object {
        val INTERVAL: Duration = Duration.ofSeconds(2)
    }
}
