package com.sleekydz86.idolglow.eventinfo.application

import com.sleekydz86.idolglow.eventinfo.application.port.out.EventMasterPagePort
import com.sleekydz86.idolglow.eventinfo.application.port.out.EventTranslationPort
import com.sleekydz86.idolglow.eventinfo.domain.EventMaster
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import org.springframework.stereotype.Component

@Component
class EventSearchSourceReader(
    private val eventMasterPagePort: EventMasterPagePort,
    private val eventTranslationPort: EventTranslationPort,
) {
    fun all(): List<EventSearchDocument> {
        val documents = mutableListOf<EventSearchDocument>()
        var page = eventMasterPagePort.findAfterId(0, PAGE_SIZE)
        while (page.isNotEmpty()) {
            documents += documentsOf(page)
            page = eventMasterPagePort.findAfterId(page.last().id, PAGE_SIZE)
        }
        return documents
    }

    private fun documentsOf(page: List<EventMaster>): List<EventSearchDocument> {
        val translations = eventTranslationPort.findByGlobalIdIn(page.map { it.globalId }).groupBy { it.globalId }
        return page.map { master ->
            EventSearchDocument.of(
                master.globalId,
                master.snapshot(),
                master.metaVersion,
                translations[master.globalId].orEmpty(),
            )
        }
    }

    companion object {
        private const val PAGE_SIZE: Int = 500
    }
}
