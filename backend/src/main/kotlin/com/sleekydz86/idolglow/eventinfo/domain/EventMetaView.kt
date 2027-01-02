package com.sleekydz86.idolglow.eventinfo.domain

import java.time.LocalDate
import java.time.LocalDateTime

data class EventMetaView(
    val globalId: String,
    val status: String,
    val mergedInto: String?,
    val title: String,
    val startDate: LocalDate?,
    val endDate: LocalDate?,
    val venue: String?,
    val updatedAt: LocalDateTime?,
) {
    companion object {
        fun of(master: EventMaster): EventMetaView = of(master.globalId, master.snapshot(), master.updatedAt)

        fun of(
            globalId: String,
            snapshot: EventMetaSnapshot,
            updatedAt: LocalDateTime?,
        ): EventMetaView =
            EventMetaView(
                globalId = globalId,
                status = snapshot.status,
                mergedInto = snapshot.mergedInto,
                title = snapshot.title,
                startDate = snapshot.startDate,
                endDate = snapshot.endDate,
                venue = snapshot.venue,
                updatedAt = updatedAt,
            )
    }
}

data class EventMetaReadRow(
    val globalId: String,
    val metaVersion: Long,
    val updatedAt: LocalDateTime?,
    val projection: EventMetaProjection?,
) {
    fun currentView(): EventMetaView? =
        projection
            ?.takeIf { it.metaVersion == metaVersion }
            ?.let { EventMetaView.of(globalId, it.snapshot(), updatedAt) }
}
