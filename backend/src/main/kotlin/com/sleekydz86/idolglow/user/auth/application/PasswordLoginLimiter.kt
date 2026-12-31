package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.infrastructure.exception.auth.LoginAttemptsExceededException
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import org.springframework.stereotype.Component
import java.time.Clock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

@Component
class PasswordLoginLimiter {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)
    private val windows = ConcurrentHashMap<String, LoginAttemptWindow>()
    private val nextPurgeAt = AtomicLong(0)

    fun acquire(account: String) {
        val now = clock.instant().epochSecond
        purgeExpired(now)
        val window =
            windows.compute(account) { _, current ->
                if (current == null || current.endsAt <= now) {
                    LoginAttemptWindow(now + WINDOW_SECONDS, 1)
                } else {
                    current.copy(count = current.count + 1)
                }
            }!!
        if (window.count > MAX_ATTEMPTS) throw LoginAttemptsExceededException(window.endsAt - now)
    }

    fun reset(account: String) {
        windows.remove(account)
    }

    internal fun trackedAccounts(): Int = windows.size

    private fun purgeExpired(now: Long) {
        val due = nextPurgeAt.get()
        if (now < due || !nextPurgeAt.compareAndSet(due, now + WINDOW_SECONDS)) return
        windows.values.removeIf { it.endsAt <= now }
    }

    private data class LoginAttemptWindow(
        val endsAt: Long,
        val count: Int,
    )

    companion object {
        private const val MAX_ATTEMPTS = 5
        private const val WINDOW_SECONDS = 900L
    }
}
