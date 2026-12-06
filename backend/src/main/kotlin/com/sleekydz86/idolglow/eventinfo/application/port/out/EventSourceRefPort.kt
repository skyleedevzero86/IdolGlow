package com.sleekydz86.idolglow.eventinfo.application.port.out

import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef

interface EventSourceRefPort {
    fun save(ref: EventSourceRef): EventSourceRef

    fun findBySourceAndSourceId(
        source: String,
        sourceId: String,
    ): EventSourceRef?

    fun findBySourceInAndSourceIdIn(
        sources: Collection<String>,
        sourceIds: Collection<String>,
    ): List<EventSourceRef>

    fun countByGlobalId(globalId: String): Long

    fun findByGlobalId(globalId: String): List<EventSourceRef>

    fun findByGlobalIdIn(globalIds: Collection<String>): List<EventSourceRef>

    fun countByMatchStatus(status: EventMatchStatus): Long

    fun findByMatchStatusIn(statuses: Collection<EventMatchStatus>): List<EventSourceRef>

    fun countByMatchStatusIn(statuses: Collection<EventMatchStatus>): Long

    fun findPageByMatchStatusIn(
        statuses: Collection<EventMatchStatus>,
        pageIndex: Int,
        size: Int,
    ): List<EventSourceRef>

    fun findAll(): List<EventSourceRef>
}
