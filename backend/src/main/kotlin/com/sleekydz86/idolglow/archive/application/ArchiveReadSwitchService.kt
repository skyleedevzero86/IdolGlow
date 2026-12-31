package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceReconciliationResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadRouteResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchHistoryResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import org.slf4j.LoggerFactory
import org.springframework.dao.ConcurrencyFailureException
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service

@Service
class ArchiveReadSwitchService(
    private val archiveReadSwitchTxService: ArchiveReadSwitchTxService,
    private val archivePlaceReconciler: ArchivePlaceReconciler,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun routes(): List<ArchiveReadRouteResponse> = archiveReadSwitchTxService.routes()

    fun history(): List<ArchiveReadSwitchHistoryResponse> = archiveReadSwitchTxService.history()

    fun reconcile(rawKind: String?): ArchivePlaceReconciliationResponse =
        archivePlaceReconciler.reconcile(ArchiveGuidePlaceKind.parse(rawKind))

    fun change(
        rawKind: String?,
        rawSource: String?,
        rawReason: String?,
    ): ArchiveReadSwitchResponse {
        val kind = ArchiveGuidePlaceKind.parse(rawKind)
        val source =
            ArchiveReadSource.ofCode(rawSource) ?: throw CustomException(ArchiveExceptionType.READ_SOURCE_INVALID)
        val changed = changeOnce(kind, source, acceptedReason(rawReason))
        val switched = changed.changed && source == ArchiveReadSource.PROJECTION
        return if (switched) changed.copy(reconciliation = archivePlaceReconciler.reconcile(kind)) else changed
    }

    private fun changeOnce(
        kind: ArchiveGuidePlaceKind,
        source: ArchiveReadSource,
        reason: String,
    ): ArchiveReadSwitchResponse =
        try {
            archiveReadSwitchTxService.change(kind, source, reason)
        } catch (e: DataIntegrityViolationException) {
            throw conflict(kind, e)
        } catch (e: ConcurrencyFailureException) {
            throw conflict(kind, e)
        }

    private fun conflict(
        kind: ArchiveGuidePlaceKind,
        cause: RuntimeException,
    ): CustomException {
        log.warn("안내 장소 읽기 경로를 동시에 바꾸려고 해 멈췄습니다. kind={}", kind, cause)
        return CustomException(ArchiveExceptionType.READ_SWITCH_CONFLICT)
    }

    private fun acceptedReason(raw: String?): String {
        val reason = raw.orEmpty().trim()
        val valid = reason.codePointCount(0, reason.length) in REASON_LENGTH && reason.none(Char::isISOControl)
        if (!valid) throw CustomException(ArchiveExceptionType.READ_REASON_INVALID)
        return reason
    }

    companion object {
        private val REASON_LENGTH: IntRange = 1..300
    }
}
