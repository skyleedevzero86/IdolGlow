package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import org.springframework.stereotype.Service

@Service
class ArchiveSearchIndexService(
    private val archiveSearchIndexPort: ArchiveSearchIndexPort,
) : ArchiveChangeHandler {
    override val consumerName: String = CONSUMER

    override val callsExternalSystem: Boolean = true

    override fun handle(message: ArchiveChangeMessage): EventMetaApplyResult {
        val document = ArchiveSearchDocument.of(message)
        return when (archiveSearchIndexPort.index(document, overwriteSameVersion = false)) {
            ArchiveSearchIndexOutcome.INDEXED -> EventMetaApplyResult.APPLIED
            ArchiveSearchIndexOutcome.STALE -> EventMetaApplyResult.STALE
        }
    }

    companion object {
        const val CONSUMER: String = "archive-search-index"
    }
}
