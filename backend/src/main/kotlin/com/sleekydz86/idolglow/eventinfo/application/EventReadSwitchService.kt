package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventReadRouteExceptionType
import org.slf4j.LoggerFactory
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataAccessException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.TransactionException

@Service
class EventReadSwitchService(
    private val eventReadSwitchTxService: EventReadSwitchTxService,
    private val eventMetaProjectionReconciler: EventMetaProjectionReconciler,
    private val eventMetaProjectionSyncService: EventMetaProjectionSyncService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun route(): EventReadRouteView = eventReadSwitchTxService.route()

    fun reconcile(): EventMetaReconciliationView =
        EventMetaReconciliationView.of(eventMetaProjectionReconciler.reconcile())

    fun backfill(): EventMetaBackfillResult {
        val startedAt = System.nanoTime()
        val targets = eventMetaProjectionReconciler.reconcile().differences.map { it.globalId }
        val results = targets.associateWith(::syncOrNull)
        val result =
            EventMetaBackfillResult(
                targets = targets.size,
                changed = results.values.count { it == true },
                failedGlobalIds = results.filterValues { it == null }.keys.toList(),
                elapsedMs = (System.nanoTime() - startedAt) / NANOS_PER_MILLI,
            )
        log.info(
            "공연 조회용 데이터를 채웠습니다. targets={} changed={} failed={}",
            result.targets,
            result.changed,
            result.failedGlobalIds.size,
        )
        return result
    }

    fun change(
        rawSource: String?,
        rawReason: String?,
    ): EventReadSwitchResult {
        val source =
            EventReadSource.ofCode(rawSource) ?: throw CustomException(EventReadRouteExceptionType.SOURCE_INVALID)
        val reason = acceptedReason(rawReason)
        repeat(MAX_CATCH_UPS) {
            try {
                return changeOnce(source, reason)
            } catch (e: CustomException) {
                if (e.getExceptionType() != EventReadRouteExceptionType.MISMATCH || !catchUp()) throw e
            }
        }
        return changeOnce(source, reason)
    }

    private fun catchUp(): Boolean {
        val differences = eventMetaProjectionReconciler.reconcile().differences
        if (differences.any { it.reason != EventMetaProjectionReconciler.VERSION }) return false
        log.info("변경이 늦게 반영된 공연을 채우고 전환을 다시 시도합니다. count={}", differences.size)
        return differences.map { syncOrNull(it.globalId) }.none { it == null }
    }

    private fun syncOrNull(globalId: String): Boolean? =
        try {
            eventMetaProjectionSyncService.syncFromOriginal(globalId)
        } catch (e: DataAccessException) {
            syncFailed(globalId, e)
        } catch (e: TransactionException) {
            syncFailed(globalId, e)
        }

    private fun syncFailed(
        globalId: String,
        cause: RuntimeException,
    ): Boolean? {
        log.warn("공연 조회용 데이터를 채우지 못했습니다. globalId={}", globalId, cause)
        return null
    }

    private fun changeOnce(
        source: EventReadSource,
        reason: String,
    ): EventReadSwitchResult =
        try {
            eventReadSwitchTxService.change(source, reason)
        } catch (e: DataIntegrityViolationException) {
            throw conflict(e)
        } catch (e: ConcurrencyFailureException) {
            throw conflict(e)
        }

    private fun conflict(cause: RuntimeException): CustomException {
        log.warn("공연 읽기 경로를 동시에 바꾸려고 해 멈췄습니다.", cause)
        return CustomException(EventReadRouteExceptionType.CONFLICT)
    }

    private fun acceptedReason(raw: String?): String {
        val reason = raw.orEmpty().trim()
        val valid = reason.codePointCount(0, reason.length) in REASON_LENGTH && reason.none(Char::isISOControl)
        if (!valid) throw CustomException(EventReadRouteExceptionType.REASON_INVALID)
        return reason
    }

    companion object {
        private const val MAX_CATCH_UPS: Int = 3
        private const val NANOS_PER_MILLI: Long = 1_000_000
        private val REASON_LENGTH: IntRange = 1..300
    }
}
