package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSearchIndexPort
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDrift
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchIndexOutcome
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventSearchExceptionType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

@Service
class EventSearchReconcileService(
    private val eventSearchSourceReader: EventSearchSourceReader,
    private val eventSearchIndexPort: EventSearchIndexPort,
    private val adminAuditService: AdminAuditService,
    private val searchMetrics: SearchMetrics,
    private val properties: EventSearchProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun reconcile(): EventSearchReconcileResult = guarded { EventSearchReconcileResult.of(compare()) }

    fun repair(): EventSearchRepairResult {
        val result = guarded { repairOnce() }
        adminAuditService.log(
            AUDIT_ACTION,
            AUDIT_TARGET,
            null,
            "reindexed=${result.reindexed} markedDeleted=${result.markedDeleted} unresolved=${result.unresolved}",
        )
        return result
    }

    @Scheduled(
        fixedDelayString = "\${app.event-search.repair-interval-ms:600000}",
        initialDelayString = "\${app.event-search.repair-initial-delay-ms:150000}",
    )
    @SchedulerLock(name = "eventSearchRepair", lockAtMostFor = "PT10M")
    fun repairScheduled() {
        if (!properties.enabled) return
        try {
            val result = repairOnce()
            if (result.reindexed + result.markedDeleted + result.unresolved > 0) {
                log.info(
                    "공연 검색 색인 자동 복구. reindexed={} markedDeleted={} unresolved={}",
                    result.reindexed,
                    result.markedDeleted,
                    result.unresolved,
                )
            }
        } catch (e: IllegalStateException) {
            log.warn("공연 검색 색인 자동 복구 실패. 다음 주기에 다시 시도합니다.", e)
        }
    }

    private fun repairOnce(): EventSearchRepairResult {
        val started = Instant.now()
        val before = compare()
        val reindexed = store(before.toReindex)
        val hidden = store(before.toHide)
        val after = if (before.total == 0) before else compare()
        val elapsed = Duration.between(started, Instant.now())
        searchMetrics.reindexed(METRIC_INDEX, MODE_REPAIR, elapsed)
        return EventSearchRepairResult(
            before = EventSearchReconcileResult.of(before),
            after = EventSearchReconcileResult.of(after),
            reindexed = reindexed.count { it == EventSearchIndexOutcome.INDEXED },
            markedDeleted = hidden.count { it == EventSearchIndexOutcome.INDEXED },
            unresolved = (reindexed + hidden).count { it == EventSearchIndexOutcome.STALE },
            elapsedMs = elapsed.toMillis(),
        )
    }

    private fun store(documents: List<EventSearchDocument>): List<EventSearchIndexOutcome> =
        documents.chunked(BATCH_SIZE).flatMap { eventSearchIndexPort.indexAll(it, overwriteSameVersion = true) }

    private fun compare(): EventSearchDrift {
        val indexed = eventSearchIndexPort.scan()
        val drift = EventSearchDrift.between(eventSearchSourceReader.all(), indexed)
        EventSearchReconcileResult.of(drift).counts().forEach { (kind, count) ->
            searchMetrics.mismatch("$METRIC_INDEX-$kind", count)
        }
        return drift
    }

    private fun <T> guarded(block: () -> T): T {
        if (!properties.enabled) throw CustomException(EventSearchExceptionType.DISABLED)
        return try {
            block()
        } catch (e: IllegalStateException) {
            log.warn("공연 검색 색인 대조 실패.", e)
            throw CustomException(EventSearchExceptionType.FAILED)
        }
    }

    companion object {
        const val AUDIT_ACTION: String = "EVENT_SEARCH_REPAIR"
        private const val AUDIT_TARGET: String = "EVENT_SEARCH"
        private const val BATCH_SIZE: Int = 200
        private const val METRIC_INDEX: String = "event"
        private const val MODE_REPAIR: String = "repair"
    }
}
