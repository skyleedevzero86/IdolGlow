package com.sleekydz86.idolglow.user.auth.application

import com.sleekydz86.idolglow.global.infrastructure.exception.auth.LoginAttemptsExceededException
import org.junit.jupiter.api.Assertions.assertDoesNotThrow
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.Callable
import java.util.concurrent.Executors

@DisplayName("비밀번호 로그인 시도 제한기")
class PasswordLoginLimiterTest {
    private val limiter = PasswordLoginLimiter()

    @DisplayName("첫 시도에서 15분이 되기 1초 전에는 막고 남은 1초를 알려 준다")
    @Test
    fun refusesUntilWindowEnds() {
        // given
        limiter.clock = fixedClock("2026-12-30T00:00:00Z")
        repeat(LIMIT) { limiter.acquire(ACCOUNT) }
        limiter.clock = fixedClock("2026-12-30T00:14:59Z")

        // when
        val thrown = assertThrows(LoginAttemptsExceededException::class.java) { limiter.acquire(ACCOUNT) }

        // then
        assertEquals(1, thrown.retryAfterSeconds)
    }

    @DisplayName("첫 시도에서 15분이 지나면 다시 허용한다")
    @Test
    fun allowsWhenWindowEnds() {
        // given
        limiter.clock = fixedClock("2026-12-30T00:00:00Z")
        repeat(LIMIT) { limiter.acquire(ACCOUNT) }

        // when
        limiter.clock = fixedClock("2026-12-30T00:15:00Z")

        // then
        assertDoesNotThrow { limiter.acquire(ACCOUNT) }
    }

    @DisplayName("같은 계정에 동시에 서른 번 시도해도 다섯 번만 허용한다")
    @Test
    fun countsConcurrentAttempts() {
        // given
        val attempts = List(CONCURRENT) { Callable { runCatching { limiter.acquire(ACCOUNT) }.isSuccess } }

        // when
        val allowed =
            Executors.newFixedThreadPool(THREADS).use { pool ->
                pool.invokeAll(attempts).count { it.get() }
            }

        // then
        assertEquals(LIMIT, allowed)
    }

    @DisplayName("시간이 지난 계정 기록은 다음 시도 때 지워 메모리에 쌓이지 않는다")
    @Test
    fun forgetsExpiredAccounts() {
        // given
        limiter.clock = fixedClock("2026-12-30T00:00:00Z")
        repeat(CONCURRENT) { limiter.acquire("old$it@test.com") }
        limiter.clock = fixedClock("2026-12-30T00:15:00Z")

        // when
        limiter.acquire(ACCOUNT)

        // then
        assertEquals(1, limiter.trackedAccounts())
    }

    private fun fixedClock(instant: String): Clock = Clock.fixed(Instant.parse(instant), ZoneOffset.UTC)

    companion object {
        private const val ACCOUNT = "fan@test.com"
        private const val LIMIT = 5
        private const val CONCURRENT = 30
        private const val THREADS = 10
    }
}
