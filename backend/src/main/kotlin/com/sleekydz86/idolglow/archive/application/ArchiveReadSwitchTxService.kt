package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadRouteResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchHistoryResponse
import com.sleekydz86.idolglow.archive.application.dto.ArchiveReadSwitchResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveReadRoutePort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveReadRoute
import com.sleekydz86.idolglow.archive.domain.ArchiveReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper

@Service
class ArchiveReadSwitchTxService(
    private val archiveReadRoutePort: ArchiveReadRoutePort,
    private val archivePlaceReconciler: ArchivePlaceReconciler,
    private val archiveStreamProperties: ArchiveStreamProperties,
    private val adminAuditService: AdminAuditService,
    private val objectMapper: ObjectMapper,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional(readOnly = true)
    fun routes(): List<ArchiveReadRouteResponse> {
        val stored = archiveReadRoutePort.findAll().associateBy { it.kind }
        return ArchiveGuidePlaceKind.entries.map { responseOf(stored[it] ?: ArchiveReadRoute(it)) }
    }

    @Transactional(readOnly = true)
    fun history(): List<ArchiveReadSwitchHistoryResponse> =
        adminAuditService.findRecentByTargetType(AUDIT_TARGET).map { log ->
            val detail = objectMapper.readValue(log.detail.orEmpty(), ArchiveReadSwitchAuditDetail::class.java)
            ArchiveReadSwitchHistoryResponse(
                auditId = log.id,
                adminUserId = log.adminUserId,
                actionCode = log.actionCode,
                kind = detail.kind,
                from = detail.from,
                to = detail.to,
                version = detail.version,
                reason = detail.reason,
                changedAt = log.createdAt,
            )
        }

    @Transactional
    fun change(
        kind: ArchiveGuidePlaceKind,
        source: ArchiveReadSource,
        reason: String,
    ): ArchiveReadSwitchResponse {
        val stored = archiveReadRoutePort.findForUpdate(kind)
        if (stored == null && source == ArchiveReadSource.ORIGINAL) {
            return ArchiveReadSwitchResponse(responseOf(ArchiveReadRoute(kind)), false, null)
        }
        val route = stored ?: archiveReadRoutePort.insert(ArchiveReadRoute(kind))
        val from = route.source
        if (from != source && source == ArchiveReadSource.PROJECTION) checkReady(kind)
        val changed = route.changeTo(source)
        if (changed) {
            archiveReadRoutePort.storeChange()
            audit(route, from, reason)
        }
        return ArchiveReadSwitchResponse(responseOf(route), changed, null)
    }

    private fun checkReady(kind: ArchiveGuidePlaceKind) {
        if (!archiveStreamProperties.enabled) {
            throw CustomException(ArchiveExceptionType.READ_SWITCH_STREAM_DISABLED)
        }
        val result = archivePlaceReconciler.reconcile(kind)
        if (result.different == 0) return
        log.warn("원본과 조회용 데이터가 달라 읽기 전환을 거부했습니다. kind={} counts={}", kind, result.counts)
        throw CustomException(ArchiveExceptionType.READ_SWITCH_MISMATCH)
    }

    private fun audit(
        route: ArchiveReadRoute,
        from: ArchiveReadSource,
        reason: String,
    ) {
        val detail =
            ArchiveReadSwitchAuditDetail(route.kind.name, from.name, route.source.name, route.version, reason)
        adminAuditService.log(
            actionCode = if (route.source == ArchiveReadSource.PROJECTION) SWITCH else REVERT,
            targetType = AUDIT_TARGET,
            targetId = null,
            detail = objectMapper.writeValueAsString(detail),
        )
    }

    private fun responseOf(route: ArchiveReadRoute): ArchiveReadRouteResponse =
        ArchiveReadRouteResponse(route.kind.name, route.source.name, route.version, route.updatedAt)

    companion object {
        const val SWITCH: String = "ARCHIVE_READ_SWITCH"
        const val REVERT: String = "ARCHIVE_READ_REVERT"
        const val AUDIT_TARGET: String = "ARCHIVE_READ_ROUTE"
    }
}

data class ArchiveReadSwitchAuditDetail(
    val kind: String,
    val from: String,
    val to: String,
    val version: Long,
    val reason: String,
)
