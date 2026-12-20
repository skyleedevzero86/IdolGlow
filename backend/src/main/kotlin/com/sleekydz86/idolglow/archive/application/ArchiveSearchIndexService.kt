package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchTranslationPort
import com.sleekydz86.idolglow.archive.domain.ArchiveChangeMessage
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.eventinfo.domain.EventMetaApplyResult
import org.springframework.stereotype.Service

@Service
class ArchiveSearchIndexService(
    private val archiveSearchIndexPort: ArchiveSearchIndexPort,
    private val archiveSearchTranslationPort: ArchiveSearchTranslationPort,
) : ArchiveChangeHandler {
    override val consumerName: String = CONSUMER

    override val callsExternalSystem: Boolean = true

    override fun handle(message: ArchiveChangeMessage): EventMetaApplyResult {
        if (ArchiveTargetType.entries.none { it.name == message.targetType && it.searchable }) {
            return EventMetaApplyResult.IGNORED
        }
        val document = ArchiveSearchDocument.of(message).let { it.withTranslations(translationsOf(it)) }
        return when (archiveSearchIndexPort.index(document, overwriteSameVersion = false)) {
            ArchiveSearchIndexOutcome.INDEXED -> EventMetaApplyResult.APPLIED
            ArchiveSearchIndexOutcome.STALE -> EventMetaApplyResult.STALE
        }
    }

    private fun translationsOf(document: ArchiveSearchDocument) =
        if (document.deleted) {
            emptyMap()
        } else {
            archiveSearchTranslationPort
                .visibleFor(document.targetType, listOf(document.targetId))[document.targetId]
                .orEmpty()
        }

    companion object {
        const val CONSUMER: String = "archive-search-index"
    }
}
