package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPagePort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaProjectionPort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMetaReadPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaProjection
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
class EventMetaProjectionReconciler(
    private val eventMasterPagePort: EventMasterPagePort,
    private val eventMetaProjectionPort: EventMetaProjectionPort,
    private val eventMetaReadPort: EventMetaReadPort,
) {
    @Transactional(readOnly = true)
    fun reconcile(): EventMetaReconciliation {
        val differences = mutableListOf<EventMetaDifference>()
        var originals = 0
        var page = eventMasterPagePort.findAfterId(0, PAGE_SIZE)
        while (page.isNotEmpty()) {
            originals += page.size
            differences += differencesOf(page)
            page = eventMasterPagePort.findAfterId(page.last().id, PAGE_SIZE)
        }
        return EventMetaReconciliation(originals, differences, eventMetaReadPort.countOrphans())
    }

    private fun differencesOf(page: List<EventMaster>): List<EventMetaDifference> {
        val projections =
            eventMetaProjectionPort.findByGlobalIdIn(page.map { it.globalId }).associateBy { it.globalId }
        return page.mapNotNull { master ->
            reasonOf(master, projections[master.globalId])?.let { EventMetaDifference(master.globalId, it) }
        }
    }

    private fun reasonOf(
        master: EventMaster,
        projection: EventMetaProjection?,
    ): String? =
        when {
            projection == null -> MISSING
            projection.metaVersion != master.metaVersion -> VERSION
            projection.snapshot() != master.snapshot() -> CONTENT
            else -> null
        }

    companion object {
        const val MISSING: String = "MISSING"
        const val VERSION: String = "VERSION"
        const val CONTENT: String = "CONTENT"
        private const val PAGE_SIZE: Int = 500
    }
}

data class EventMetaDifference(
    val globalId: String,
    val reason: String,
)

data class EventMetaReconciliation(
    val originals: Int,
    val differences: List<EventMetaDifference>,
    val orphans: Long,
)
