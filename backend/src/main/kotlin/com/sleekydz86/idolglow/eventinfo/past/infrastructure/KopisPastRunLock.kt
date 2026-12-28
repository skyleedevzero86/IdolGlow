package com.sleekydz86.idolglow.eventinfo.past.infrastructure

import com.sleekydz86.idolglow.eventinfo.past.application.port.out.KopisPastRunLockPort
import org.springframework.jdbc.core.JdbcTemplate

class KopisPastRunLock(
    private val jdbcTemplate: JdbcTemplate,
) : KopisPastRunLockPort {
    override fun tryAcquire(): AutoCloseable? {
        val acquired = jdbcTemplate.queryForObject("select pg_try_advisory_lock(?)", Boolean::class.java, LOCK_KEY)
        if (acquired != true) return null
        return AutoCloseable {
            jdbcTemplate.queryForObject("select pg_advisory_unlock(?)", Boolean::class.java, LOCK_KEY)
        }
    }

    companion object {
        private const val LOCK_KEY: Long = 2_024_350_001L
    }
}
