package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap

@Component
class ArchivePlaceViewRateLimiter(
    private val properties: ArchivePlaceViewProperties,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)
    private val counts = ConcurrentHashMap<String, Int>()

    @Volatile private var minute: Long = Long.MIN_VALUE

    fun tryAcquire(addressToken: String): Boolean {
        moveTo(clock.instant().epochSecond / SECONDS_PER_MINUTE)
        val count = counts.merge(addressToken, 1, Int::plus) ?: 1
        return count <= properties.rateLimitPerMinute
    }

    internal fun reset() {
        synchronized(this) {
            counts.clear()
            minute = Long.MIN_VALUE
        }
    }

    private fun moveTo(current: Long) {
        if (minute == current) return
        synchronized(this) {
            if (minute == current) return
            counts.clear()
            minute = current
        }
    }

    private companion object {
        const val SECONDS_PER_MINUTE = 60L
    }
}
