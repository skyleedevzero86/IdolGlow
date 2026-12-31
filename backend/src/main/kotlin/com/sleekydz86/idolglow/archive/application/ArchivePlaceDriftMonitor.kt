package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceDifference
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveReadRoutePort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.TransactionException
import java.time.Clock
import java.time.Duration
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

@Component
class ArchivePlaceDriftMonitor(
    private val archiveReadRoutePort: ArchiveReadRoutePort,
    private val archivePlaceReconciler: ArchivePlaceReconciler,
    private val archivePlaceReadMetrics: ArchivePlaceReadMetrics,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    private val firstSeen = ConcurrentHashMap<String, LocalDateTime>()

    private val failureWindows =
        ArchiveGuidePlaceKind.entries.associateWith { ArchivePlaceReadFailureWindow(REVERT_FAILURE_WINDOW) }

    internal var clock: Clock = Clock.systemDefaultZone()

    @Scheduled(
        initialDelayString = "\${app.archive.place-read.monitor-initial-delay-ms:30000}",
        fixedDelayString = "\${app.archive.place-read.monitor-interval-ms:60000}",
    )
    fun check() {
        ArchiveGuidePlaceKind.entries.forEach { kind ->
            try {
                archivePlaceReadMetrics.updateDrift(kind, driftOf(kind))
            } catch (e: DataAccessException) {
                logFailure(kind, e)
            } catch (e: TransactionException) {
                logFailure(kind, e)
            }
        }
    }

    private fun logFailure(
        kind: ArchiveGuidePlaceKind,
        cause: RuntimeException,
    ) = log.warn("안내 장소 원본과 조회용 데이터를 대조하지 못했습니다. kind={}", kind, cause)

    private fun driftOf(kind: ArchiveGuidePlaceKind): ArchivePlaceDrift {
        val failures = failureWindows.getValue(kind)
        if (archiveReadRoutePort.currentSource(kind) != ArchiveReadSource.PROJECTION) {
            forgetExcept(kind, emptySet())
            failures.restart(LocalDateTime.now(clock), archivePlaceReadMetrics.readFailures(kind))
            return ArchivePlaceDrift()
        }
        val failed = failures.failuresUntil(LocalDateTime.now(clock), archivePlaceReadMetrics.readFailures(kind))
        if (failed >= REVERT_FAILURES) {
            log.error("안내 장소 새 조회가 잇달아 실패해 원본으로 복귀할 기준에 닿았습니다. kind={} failures={}", kind, failed)
        }
        val result = archivePlaceReconciler.reconcile(kind, Int.MAX_VALUE)
        val now = LocalDateTime.now(clock)
        forgetExcept(kind, result.differences.map { keyOf(kind, it) }.toSet())
        val oldest = result.differences.maxOfOrNull { ageSeconds(kind, it, now) } ?: 0
        val drift = ArchivePlaceDrift(result.different, oldest)
        if (drift.count > 0) report(kind, drift, result.counts.any { it.reason in REVERT_NOW })
        return drift
    }

    private fun ageSeconds(
        kind: ArchiveGuidePlaceKind,
        difference: ArchivePlaceDifference,
        now: LocalDateTime,
    ): Long {
        val started = minOf(difference.since ?: now, now)
        val seen = firstSeen.merge(keyOf(kind, difference), started, ::minOf) ?: started
        return Duration.between(seen, now).seconds
    }

    private fun report(
        kind: ArchiveGuidePlaceKind,
        drift: ArchivePlaceDrift,
        contentBroken: Boolean,
    ) {
        if (contentBroken || drift.oldestSeconds >= REVERT_SECONDS) {
            log.error(
                "안내 장소 읽기를 원본으로 복귀할 기준에 닿았습니다. kind={} count={} seconds={}",
                kind,
                drift.count,
                drift.oldestSeconds,
            )
        } else if (drift.oldestSeconds >= WARN_SECONDS) {
            log.warn("안내 장소 조회용 데이터가 뒤처졌습니다. kind={} count={} seconds={}", kind, drift.count, drift.oldestSeconds)
        }
    }

    private fun forgetExcept(
        kind: ArchiveGuidePlaceKind,
        kept: Set<String>,
    ) {
        firstSeen.keys.removeIf { it.startsWith("$kind:") && it !in kept }
    }

    private fun keyOf(
        kind: ArchiveGuidePlaceKind,
        difference: ArchivePlaceDifference,
    ): String = "$kind:${difference.placeId}"

    companion object {
        const val WARN_SECONDS: Long = 60
        const val REVERT_SECONDS: Long = 300
        const val REVERT_FAILURES: Int = 5
        val REVERT_FAILURE_WINDOW: Duration = Duration.ofMinutes(5)
        private val REVERT_NOW = setOf(ArchivePlaceReconciler.CONTENT, ArchivePlaceReconciler.INVALID_CONTENT)
    }
}
