package com.sleekydz86.idolglow.archive.application.port.out

import com.sleekydz86.idolglow.archive.domain.ArchiveIndexedEntry
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchIndexOutcome
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter

interface ArchiveSearchIndexPort {
    fun index(
        document: ArchiveSearchDocument,
        overwriteSameVersion: Boolean,
    ): ArchiveSearchIndexOutcome

    fun search(
        query: String,
        size: Int,
        filter: ArchiveArticleFilter = ArchiveArticleFilter.NONE,
        targetType: ArchiveTargetType? = null,
    ): List<ArchiveSearchHit>

    fun scan(): List<ArchiveIndexedEntry>
}
