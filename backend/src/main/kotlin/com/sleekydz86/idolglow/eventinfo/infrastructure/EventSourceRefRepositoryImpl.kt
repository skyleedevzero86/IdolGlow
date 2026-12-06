package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventSourceRefPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMatchStatus
import com.sleekydz86.idolglow.eventinfo.domain.EventSourceRef
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Repository

@Repository
class EventSourceRefRepositoryImpl(
    private val eventSourceRefJpaRepository: EventSourceRefJpaRepository,
) : EventSourceRefPort {
    override fun save(ref: EventSourceRef): EventSourceRef = eventSourceRefJpaRepository.saveAndFlush(ref)

    override fun findBySourceAndSourceId(
        source: String,
        sourceId: String,
    ): EventSourceRef? = eventSourceRefJpaRepository.findBySourceAndSourceId(source, sourceId)

    override fun findBySourceInAndSourceIdIn(
        sources: Collection<String>,
        sourceIds: Collection<String>,
    ): List<EventSourceRef> = eventSourceRefJpaRepository.findBySourceInAndSourceIdIn(sources, sourceIds)

    override fun findByGlobalId(globalId: String): List<EventSourceRef> =
        eventSourceRefJpaRepository.findByGlobalId(globalId)

    override fun findByGlobalIdIn(globalIds: Collection<String>): List<EventSourceRef> =
        if (globalIds.isEmpty()) emptyList() else eventSourceRefJpaRepository.findByGlobalIdIn(globalIds)

    override fun countByGlobalId(globalId: String): Long = eventSourceRefJpaRepository.countByGlobalId(globalId)

    override fun countByMatchStatus(status: EventMatchStatus): Long =
        eventSourceRefJpaRepository.countByMatchStatus(status)

    override fun findByMatchStatusIn(statuses: Collection<EventMatchStatus>): List<EventSourceRef> =
        if (statuses.isEmpty()) {
            emptyList()
        } else {
            eventSourceRefJpaRepository.findByMatchStatusIn(statuses)
        }

    override fun countByMatchStatusIn(statuses: Collection<EventMatchStatus>): Long =
        eventSourceRefJpaRepository.countByMatchStatusIn(statuses)

    override fun findPageByMatchStatusIn(
        statuses: Collection<EventMatchStatus>,
        pageIndex: Int,
        size: Int,
    ): List<EventSourceRef> =
        eventSourceRefJpaRepository.findByMatchStatusInOrderBySourceAscSourceIdAsc(
            statuses,
            PageRequest.of(pageIndex, size),
        )

    override fun findAll(): List<EventSourceRef> = eventSourceRefJpaRepository.findAll()
}
