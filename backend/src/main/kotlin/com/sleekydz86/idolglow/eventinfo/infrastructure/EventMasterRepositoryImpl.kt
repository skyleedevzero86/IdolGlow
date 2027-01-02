package com.sleekydz86.idolglow.eventinfo.infrastructure

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPagePort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMasterStatus
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Repository
import java.time.LocalDateTime

@Repository
class EventMasterRepositoryImpl(
    private val eventMasterJpaRepository: EventMasterJpaRepository,
) : EventMasterPort,
    EventMasterPagePort {
    override fun save(master: EventMaster): EventMaster = eventMasterJpaRepository.saveAndFlush(master)

    override fun findByGlobalId(globalId: String): EventMaster? = eventMasterJpaRepository.findByGlobalId(globalId)

    override fun findActiveByNormalizedTitle(normalizedTitle: String): List<EventMaster> =
        eventMasterJpaRepository.findByNormalizedTitleAndStatus(normalizedTitle, EventMasterStatus.ACTIVE)

    override fun findChangedAfter(
        updatedAt: LocalDateTime,
        globalId: String,
        until: LocalDateTime,
        limit: Int,
    ): List<EventMaster> =
        eventMasterJpaRepository.findChangedAfter(updatedAt, globalId, until, PageRequest.of(0, limit))

    override fun count(): Long = eventMasterJpaRepository.count()

    override fun findAfterId(
        id: Long,
        limit: Int,
    ): List<EventMaster> = eventMasterJpaRepository.findByIdGreaterThanOrderByIdAsc(id, PageRequest.of(0, limit))

    override fun findByGlobalIdIn(globalIds: Collection<String>): List<EventMaster> =
        if (globalIds.isEmpty()) emptyList() else eventMasterJpaRepository.findByGlobalIdIn(globalIds)
}
