package com.sleekydz86.idolglow.archive.application.port.out

import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetter
import com.sleekydz86.idolglow.archive.domain.ArchiveDeadLetterChange
import com.sleekydz86.idolglow.archive.domain.ArchiveMetaProjection
import com.sleekydz86.idolglow.archive.domain.ArchiveOutbox
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import java.time.LocalDateTime

interface ArchiveOutboxPort {
    fun save(outbox: ArchiveOutbox): ArchiveOutbox

    fun findUnsent(limit: Int): List<ArchiveOutbox>

    fun findById(id: Long): ArchiveOutbox?

    fun deleteSentBefore(threshold: LocalDateTime): Int
}

interface ArchiveMetaProjectionPort {
    fun find(
        targetType: ArchiveTargetType,
        targetId: Long,
    ): ArchiveMetaProjection?

    fun findForUpdate(
        targetType: ArchiveTargetType,
        targetId: Long,
    ): ArchiveMetaProjection?

    fun save(projection: ArchiveMetaProjection): ArchiveMetaProjection

    fun deleteDeletedBefore(threshold: LocalDateTime): Int
}

interface ArchiveDeadLetterPort {
    fun save(deadLetter: ArchiveDeadLetter): ArchiveDeadLetter

    fun findById(id: Long): ArchiveDeadLetter?

    fun findByIdForUpdate(id: Long): ArchiveDeadLetter?

    fun findChange(id: Long): ArchiveDeadLetterChange?

    fun exists(
        consumerName: String,
        eventId: String,
    ): Boolean

    fun findRecent(pendingOnly: Boolean): List<ArchiveDeadLetter>
}
