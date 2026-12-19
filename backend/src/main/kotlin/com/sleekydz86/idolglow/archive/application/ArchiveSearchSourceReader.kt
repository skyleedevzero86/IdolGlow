package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchDocument
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import org.springframework.stereotype.Component
import org.springframework.transaction.annotation.Transactional

@Component
@Transactional(readOnly = true)
class ArchiveSearchSourceReader(
    private val idolglowArticleRepository: IdolGlowArticleRepository,
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
) {
    fun articlesAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSearchDocument> =
        idolglowArticleRepository.findArchivedAfter(afterId, limit).map {
            val snapshot = it.archiveSnapshot().toChangeSnapshot()
            ArchiveSearchDocument(ArchiveTargetType.ARTICLE, it.id, it.archiveVersion, false, snapshot)
        }

    fun schoolsAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSearchDocument> =
        archiveSchoolRepository.findPublishedAfter(afterId, limit).map {
            ArchiveSearchDocument(ArchiveTargetType.SCHOOL, it.id, it.version, false, it.changeSnapshot())
        }

    fun placesAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSearchDocument> =
        ArchiveGuidePlaceKind.entries
            .flatMap(archiveGuidePlaceRepository::findPublishedByKind)
            .filter { it.id > afterId }
            .sortedBy { it.id }
            .take(limit)
            .map { ArchiveSearchDocument(ArchiveTargetType.GUIDE_PLACE, it.id, it.version, false, it.changeSnapshot()) }
}
