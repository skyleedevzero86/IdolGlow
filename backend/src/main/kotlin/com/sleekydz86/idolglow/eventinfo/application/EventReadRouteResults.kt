package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.domain.EventReadRoute
import java.time.LocalDateTime

data class EventReadRouteView(
    val scope: String,
    val source: String,
    val version: Long,
    val changedAt: LocalDateTime?,
) {
    companion object {
        fun of(route: EventReadRoute): EventReadRouteView =
            EventReadRouteView(route.scope, route.source.name, route.version, route.updatedAt)
    }
}

data class EventMetaReconciliationView(
    val originals: Int,
    val different: Int,
    val missing: Int,
    val versionMismatch: Int,
    val contentMismatch: Int,
    val orphans: Long,
    val samples: List<EventMetaDifference>,
) {
    companion object {
        private const val SAMPLE_LIMIT: Int = 20

        fun of(result: EventMetaReconciliation): EventMetaReconciliationView {
            val counts = result.differences.groupingBy { it.reason }.eachCount()
            return EventMetaReconciliationView(
                originals = result.originals,
                different = result.differences.size,
                missing = counts[EventMetaProjectionReconciler.MISSING] ?: 0,
                versionMismatch = counts[EventMetaProjectionReconciler.VERSION] ?: 0,
                contentMismatch = counts[EventMetaProjectionReconciler.CONTENT] ?: 0,
                orphans = result.orphans,
                samples = result.differences.take(SAMPLE_LIMIT),
            )
        }
    }
}

data class EventMetaBackfillResult(
    val targets: Int,
    val changed: Int,
    val failedGlobalIds: List<String>,
    val elapsedMs: Long,
)

data class EventReadSwitchResult(
    val route: EventReadRouteView,
    val changed: Boolean,
)
