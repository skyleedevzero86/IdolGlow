package com.sleekydz86.idolglow.eventinfo.application.port.out

import com.sleekydz86.idolglow.eventinfo.domain.EventSearchDocument
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchHit
import com.sleekydz86.idolglow.eventinfo.domain.EventSearchIndexOutcome

interface EventSearchIndexPort {
    fun index(
        document: EventSearchDocument,
        overwriteSameVersion: Boolean,
    ): EventSearchIndexOutcome

    fun indexAll(
        documents: List<EventSearchDocument>,
        overwriteSameVersion: Boolean,
    ): List<EventSearchIndexOutcome> = documents.map { index(it, overwriteSameVersion) }

    fun scan(): List<EventSearchDocument>

    fun search(
        query: String,
        size: Int,
    ): List<EventSearchHit>
}
