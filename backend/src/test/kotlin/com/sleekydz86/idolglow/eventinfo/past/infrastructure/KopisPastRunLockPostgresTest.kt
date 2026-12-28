package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.jdbc.core.JdbcTemplate
import java.time.Duration

@DisplayName("KOPIS 지난 공연 하나만 돌게 하기 (PostgreSQL)")
class KopisPastRunLockPostgresTest {
    private val first = KopisPastTestDatabase.connect()
    private val second = KopisPastTestDatabase.connect()

    @AfterEach
    fun tearDown() {
        first.destroy()
        second.destroy()
    }

    @DisplayName("다른 연결이 잡고 있으면 못 잡고 놓으면 잡는다")
    @Test
    fun onlyOneHolder() {
        // given
        val lease = KopisPastRunLock(JdbcTemplate(first)).tryAcquire()

        // when
        val whileHeld = KopisPastRunLock(JdbcTemplate(second)).tryAcquire()
        lease?.close()
        val afterRelease = KopisPastRunLock(JdbcTemplate(second)).tryAcquire()

        // then
        assertNotNull(lease)
        assertNull(whileHeld)
        assertNotNull(afterRelease)
    }

    @DisplayName("놓지 못하고 연결이 끊겨도 다음 실행이 잡을 수 있다")
    @Test
    fun releasedWhenConnectionEnds() {
        // given
        assertNotNull(KopisPastRunLock(JdbcTemplate(first)).tryAcquire())

        // when
        first.destroy()
        val acquired = acquireWithin(Duration.ofSeconds(5))

        // then
        assertNotNull(acquired)
    }

    private fun acquireWithin(limit: Duration): AutoCloseable? {
        val deadline = System.nanoTime() + limit.toNanos()
        val lock = KopisPastRunLock(JdbcTemplate(second))
        var lease = lock.tryAcquire()
        while (lease == null && System.nanoTime() < deadline) {
            Thread.sleep(50)
            lease = lock.tryAcquire()
        }
        return lease
    }
}
