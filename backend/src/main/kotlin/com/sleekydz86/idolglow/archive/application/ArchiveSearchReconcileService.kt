package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchReconcileResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchRepairResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDrift
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.infrastructure.search.SearchMetrics
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Service
import java.time.Duration
import java.time.Instant

@Service
class ArchiveSearchReconcileService(
    private val archiveSearchSourceReader: ArchiveSearchSourceReader,
    private val archiveSearchIndexPort: ArchiveSearchIndexPort,
    private val adminAuditService: AdminAuditService,
    private val searchMetrics: SearchMetrics,
    private val properties: ArchiveSearchProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun reconcile(): ArchiveSearchReconcileResponse = guarded { response(compare()) }

    fun repair(): ArchiveSearchRepairResponse {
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
        fixedDelayString = "\${app.archive.search.repair-interval-ms:600000}",
        initialDelayString = "\${app.archive.search.repair-initial-delay-ms:120000}",
    )
    @SchedulerLock(name = "archiveSearchRepair", lockAtMostFor = "PT10M")
    fun repairScheduled() {
        if (!properties.enabled) return
        try {
            val result = repairOnce()
            if (result.before.total() > 0) {
                log.info(
                    "아카이브 검색 색인 자동 복구. reindexed={} markedDeleted={} unresolved={}",
                    result.reindexed,
                    result.markedDeleted,
                    result.unresolved,
                )
            }
        } catch (e: IllegalStateException) {
            log.warn("아카이브 검색 색인 자동 복구 실패. 다음 주기에 다시 시도합니다.", e)
        }
    }

    internal fun repairOnce(): ArchiveSearchRepairResponse {
        val started = Instant.now()
        val before = compare()
        val reindexed = before.toReindex.map { archiveSearchIndexPort.index(it, overwriteSameVersion = true) }
        val marked = before.orphans.map { archiveSearchIndexPort.index(tombstoneOf(it), overwriteSameVersion = true) }
        val after = compare()
        val elapsed = Duration.between(started, Instant.now())
        searchMetrics.reindexed(METRIC_INDEX, MODE_REPAIR, elapsed)
        return ArchiveSearchRepairResponse(
            before = response(before),
            after = response(after),
            reindexed = reindexed.count { it == ArchiveSearchIndexOutcome.INDEXED },
            markedDeleted = marked.count { it == ArchiveSearchIndexOutcome.INDEXED },
            unresolved = (reindexed + marked).count { it == ArchiveSearchIndexOutcome.STALE },
            elapsedMs = elapsed.toMillis(),
        )
    }

    private fun compare(): ArchiveSearchDrift {
        val drift = ArchiveSearchDrift.between(archiveSearchSourceReader.all(), archiveSearchIndexPort.scan())
        searchMetrics.mismatch(KIND_MISSING, drift.missing.size)
        searchMetrics.mismatch(KIND_VERSION, drift.versionMismatch.size)
        searchMetrics.mismatch(KIND_TRANSLATION, drift.translationMismatch.size)
        searchMetrics.mismatch(KIND_ORPHAN, drift.orphans.size)
        return drift
    }

    private fun tombstoneOf(entry: ArchiveIndexedEntry): ArchiveSearchDocument =
        ArchiveSearchDocument(entry.targetType, entry.targetId, entry.version, deleted = true, snapshot = null)

    private fun response(drift: ArchiveSearchDrift): ArchiveSearchReconcileResponse =
        ArchiveSearchReconcileResponse(
            expected = drift.expected,
            indexedLive = drift.indexedLive,
            missing = drift.missing.size,
            versionMismatch = drift.versionMismatch.size,
            translationMismatch = drift.translationMismatch.size,
            orphan = drift.orphans.size,
            samples =
                mapOf(
                    KIND_MISSING to drift.missing.map { it.documentId }.take(SAMPLE_LIMIT),
                    KIND_VERSION to drift.versionMismatch.map { it.documentId }.take(SAMPLE_LIMIT),
                    KIND_TRANSLATION to drift.translationMismatch.map { it.documentId }.take(SAMPLE_LIMIT),
                    KIND_ORPHAN to drift.orphans.map { "${it.targetType.name}-${it.targetId}" }.take(SAMPLE_LIMIT),
                ),
        )

    private fun ArchiveSearchReconcileResponse.total(): Int = missing + versionMismatch + translationMismatch + orphan

    private fun <T> guarded(block: () -> T): T {
        if (!properties.enabled) throw CustomException(ArchiveExceptionType.SEARCH_DISABLED)
        return try {
            block()
        } catch (e: IllegalStateException) {
            log.warn("아카이브 검색 색인 대조 실패.", e)
            throw CustomException(ArchiveExceptionType.SEARCH_FAILED)
        }
    }

    companion object {
        private const val SAMPLE_LIMIT: Int = 20
        private const val METRIC_INDEX: String = "archive"
        private const val MODE_REPAIR: String = "repair"
        const val KIND_MISSING: String = "missing"
        const val KIND_VERSION: String = "version"
        const val KIND_TRANSLATION: String = "translation"
        const val KIND_ORPHAN: String = "orphan"
        private const val AUDIT_ACTION = "ARCHIVE_SEARCH_REPAIR"
        private const val AUDIT_TARGET = "ARCHIVE_SEARCH"
    }
}
