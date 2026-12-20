package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchTranslationPort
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
    private val archiveSearchTranslationPort: ArchiveSearchTranslationPort,
) {
    fun all(): List<ArchiveSearchDocument> =
        everyPage(::articlesAfter) + everyPage(::schoolsAfter) + everyPage(::placesAfter)

    fun articlesAfter(
        afterId: Long,
        limit: Int,
    ): List<ArchiveSearchDocument> =
        idolglowArticleRepository.findArchivedAfter(afterId, limit).map {
            val snapshot = it.archiveSnapshot().toChangeSnapshot()
            ArchiveSearchDocument(ArchiveTargetType.ARTICLE, it.id, it.archiveVersion, false, snapshot)
        }.withTranslations(ArchiveTargetType.ARTICLE)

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
            .withTranslations(ArchiveTargetType.GUIDE_PLACE)

    private fun List<ArchiveSearchDocument>.withTranslations(type: ArchiveTargetType): List<ArchiveSearchDocument> {
        val found = archiveSearchTranslationPort.visibleFor(type, map { it.targetId })
        return map { it.withTranslations(found[it.targetId].orEmpty()) }
    }

    private fun everyPage(pageAfter: (Long, Int) -> List<ArchiveSearchDocument>): List<ArchiveSearchDocument> {
        val documents = mutableListOf<ArchiveSearchDocument>()
        var page = pageAfter(0, PAGE_SIZE)
        while (page.isNotEmpty()) {
            documents += page
            page = pageAfter(page.last().targetId, PAGE_SIZE)
        }
        return documents
    }

    companion object {
        private const val PAGE_SIZE: Int = 200
    }
}
