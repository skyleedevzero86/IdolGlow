package com.sleekydz86.idolglow.eventinfo.application.port.out

import com.sleekydz86.idolglow.eventinfo.domain.EventMaster

interface EventMasterPagePort {
    fun findAfterId(
        id: Long,
        limit: Int,
    ): List<EventMaster>

    fun findByGlobalIdIn(globalIds: Collection<String>): List<EventMaster>
}
