package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventReadRoutePort
import com.sleekydz86.idolglow.eventinfo.domain.EventReadRoute
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.eventinfo.EventReadRouteExceptionType
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import tools.jackson.databind.ObjectMapper

@Service
class EventReadSwitchTxService(
    private val eventReadRoutePort: EventReadRoutePort,
    private val eventMetaProjectionReconciler: EventMetaProjectionReconciler,
    private val eventMetaStreamProperties: EventMetaStreamProperties,
    private val adminAuditService: AdminAuditService,
    private val objectMapper: ObjectMapper,
) {
    @Transactional(readOnly = true)
    fun route(): EventReadRouteView = EventReadRouteView.of(eventReadRoutePort.find() ?: EventReadRoute())

    @Transactional
    fun change(
        source: EventReadSource,
        reason: String,
    ): EventReadSwitchResult {
        val stored = eventReadRoutePort.findForUpdate()
        val from = stored?.source ?: EventReadSource.ORIGINAL
        if (from == source) return EventReadSwitchResult(EventReadRouteView.of(stored ?: EventReadRoute()), false)
        if (source == EventReadSource.PROJECTION) checkReady()
        val route = stored ?: eventReadRoutePort.insert(EventReadRoute())
        route.changeTo(source)
        eventReadRoutePort.storeChange()
        audit(route, from, reason)
        return EventReadSwitchResult(EventReadRouteView.of(route), true)
    }

    private fun checkReady() {
        if (!eventMetaStreamProperties.enabled) throw CustomException(EventReadRouteExceptionType.STREAM_DISABLED)
        if (eventMetaProjectionReconciler.reconcile().differences.isNotEmpty()) {
            throw CustomException(EventReadRouteExceptionType.MISMATCH)
        }
    }

    private fun audit(
        route: EventReadRoute,
        from: EventReadSource,
        reason: String,
    ) {
        val detail =
            mapOf("from" to from.name, "to" to route.source.name, "version" to route.version, "reason" to reason)
        adminAuditService.log(
            actionCode = if (route.source == EventReadSource.PROJECTION) SWITCH else REVERT,
            targetType = AUDIT_TARGET,
            targetId = null,
            detail = objectMapper.writeValueAsString(detail),
        )
    }

    companion object {
        const val SWITCH: String = "EVENT_READ_SWITCH"
        const val REVERT: String = "EVENT_READ_REVERT"
        const val AUDIT_TARGET: String = "EVENT_READ_ROUTE"
    }
}
