package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaReadPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventReadRoutePort
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import io.micrometer.core.instrument.Gauge
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.util.concurrent.atomic.AtomicLong

@Component
class EventMetaDriftMonitor(
    private val eventReadRoutePort: EventReadRoutePort,
    private val eventMetaReadPort: EventMetaReadPort,
    meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)
    private val behind = AtomicLong()
    private val lastingChecks = AtomicLong()

    init {
        Gauge
            .builder(METRIC, behind) { it.get().toDouble() }
            .description("조회용 데이터로 전환한 동안 원본보다 늦거나 빠진 공연 수")
            .register(meterRegistry)
    }

    @Scheduled(
        initialDelayString = "\${app.event-meta.read.monitor-initial-delay-ms:45000}",
        fixedDelayString = "\${app.event-meta.read.monitor-interval-ms:60000}",
    )
    fun check() {
        try {
            val switched = eventReadRoutePort.currentSource() == EventReadSource.PROJECTION
            behind.set(if (switched) eventMetaReadPort.countBehind() else 0)
            report()
        } catch (e: DataAccessException) {
            log.warn("공연 원본과 조회용 데이터를 대조하지 못했습니다.", e)
        }
    }

    private fun report() {
        if (behind.get() == 0L) {
            lastingChecks.set(0)
            return
        }
        val checks = lastingChecks.incrementAndGet()
        if (checks >= REVERT_CHECKS) {
            log.error("공연 읽기를 원본으로 복귀할 기준에 닿았습니다. behind={} checks={}", behind.get(), checks)
        } else if (checks > 1) {
            log.warn("공연 조회용 데이터가 뒤처졌습니다. behind={} checks={}", behind.get(), checks)
        }
    }

    companion object {
        const val METRIC: String = "event_meta_projection_behind"
        private const val REVERT_CHECKS: Long = 5
    }
}
