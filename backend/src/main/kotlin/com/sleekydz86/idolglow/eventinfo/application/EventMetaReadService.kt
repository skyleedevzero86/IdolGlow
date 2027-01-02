package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaReadPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventReadRoutePort
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaReadRow
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaView
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import io.micrometer.core.instrument.MeterRegistry
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class EventMetaReadService(
    private val eventReadRoutePort: EventReadRoutePort,
    private val eventMasterPort: EventMasterPort,
    private val eventMetaReadPort: EventMetaReadPort,
    private val meterRegistry: MeterRegistry,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun findChangedAfter(
        updatedAt: LocalDateTime,
        globalId: String,
        until: LocalDateTime,
        limit: Int,
    ): List<EventMetaView> =
        read(
            projected = { eventMetaReadPort.findChangedAfter(updatedAt, globalId, until, limit) },
            original = {
                eventMasterPort.findChangedAfter(updatedAt, globalId, until, limit).map { EventMetaView.of(it) }
            },
        )

    fun find(globalId: String): EventMetaView? =
        read(
            projected = { listOfNotNull(eventMetaReadPort.find(globalId)) },
            original = { listOfNotNull(eventMasterPort.findByGlobalId(globalId)).map { EventMetaView.of(it) } },
        ).firstOrNull()

    private fun read(
        projected: () -> List<EventMetaReadRow>,
        original: () -> List<EventMetaView>,
    ): List<EventMetaView> {
        val (views, result) = projectedOrReason(projected)
        count(result)
        return views ?: original()
    }

    private fun projectedOrReason(projected: () -> List<EventMetaReadRow>): Pair<List<EventMetaView>?, String> =
        try {
            when (eventReadRoutePort.currentSource()) {
                EventReadSource.ORIGINAL -> null to ORIGINAL
                EventReadSource.PROJECTION -> currentOrBehind(projected())
            }
        } catch (e: DataAccessException) {
            log.warn("공연 조회용 데이터를 읽지 못해 원본에서 읽습니다.", e)
            null to FAILED
        }

    private fun currentOrBehind(rows: List<EventMetaReadRow>): Pair<List<EventMetaView>?, String> {
        val views = rows.mapNotNull { it.currentView() }
        if (views.size == rows.size) return views to PROJECTION
        log.info("공연 조회용 데이터가 원본보다 늦어 원본에서 읽습니다. behind={}", rows.size - views.size)
        return null to BEHIND
    }

    private fun count(result: String) = meterRegistry.counter(METRIC, "result", result).increment()

    companion object {
        const val METRIC: String = "event_meta_read"
        const val ORIGINAL: String = "original"
        const val PROJECTION: String = "projection"
        const val BEHIND: String = "original_behind"
        const val FAILED: String = "original_failed"
    }
}
