package com.sleekydz86.idolglow.eventinfo.application.port.out

import com.sleekydz86.idolglow.eventinfo.domain.EventMetaReadRow
import com.sleekydz86.idolglow.eventinfo.domain.EventReadRoute
import com.sleekydz86.idolglow.eventinfo.domain.EventReadSource
import java.time.LocalDateTime

interface EventMetaReadPort {
    fun findChangedAfter(
        updatedAt: LocalDateTime,
        globalId: String,
        until: LocalDateTime,
        limit: Int,
    ): List<EventMetaReadRow>

    fun find(globalId: String): EventMetaReadRow?

    fun countBehind(): Long

    fun countOrphans(): Long
}

interface EventReadRoutePort {
    fun currentSource(): EventReadSource

    fun find(): EventReadRoute?

    fun findForUpdate(): EventReadRoute?

    fun insert(route: EventReadRoute): EventReadRoute

    fun storeChange()
}
