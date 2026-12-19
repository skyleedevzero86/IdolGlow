package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchItem
import com.sleekydz86.idolglow.archive.application.dto.ArchiveSearchResponse
import com.sleekydz86.idolglow.archive.application.port.out.ArchiveSearchIndexPort
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolRepository
import com.sleekydz86.idolglow.archive.domain.ArchiveSearchHit
import com.sleekydz86.idolglow.archive.domain.ArchiveTargetType
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.idolglowissue.domain.ArchiveArticleFilter
import com.sleekydz86.idolglow.idolglowissue.domain.IdolGlowArticleRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate

@Service
class ArchiveSearchQueryService(
    private val archiveSearchIndexPort: ArchiveSearchIndexPort,
    private val idolglowArticleRepository: IdolGlowArticleRepository,
    private val archiveSchoolRepository: ArchiveSchoolRepository,
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val properties: ArchiveSearchProperties,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    fun searchForVisitors(
        query: String?,
        size: Int?,
        filter: ArchiveArticleFilter = ArchiveArticleFilter.NONE,
        targetType: ArchiveTargetType? = null,
    ): ArchiveSearchResponse {
        val text = acceptedQuery(query)
        val limit = limitOf(size)
        val fetched = hits(text, minOf(limit * VISITOR_FETCH_FACTOR, VISITOR_FETCH_MAX), filter, targetType)
        return ArchiveSearchResponse(text, verified(fetched).filter { it.published }.take(limit))
    }

    fun searchForAdmins(
        query: String?,
        size: Int?,
        filter: ArchiveArticleFilter = ArchiveArticleFilter.NONE,
        targetType: ArchiveTargetType? = null,
    ): ArchiveSearchResponse {
        val text = acceptedQuery(query)
        return ArchiveSearchResponse(text, verified(hits(text, limitOf(size), filter, targetType)))
    }

    private fun acceptedQuery(query: String?): String {
        if (!properties.enabled) throw CustomException(ArchiveExceptionType.SEARCH_DISABLED)
        val text = query.orEmpty().trim()
        if (text.codePointCount(0, text.length) !in QUERY_LENGTH) {
            throw CustomException(ArchiveExceptionType.SEARCH_QUERY_INVALID)
        }
        return text
    }

    private fun limitOf(size: Int?): Int = (size ?: properties.defaultSize).coerceIn(1, properties.maxSize)

    private fun hits(
        text: String,
        size: Int,
        filter: ArchiveArticleFilter,
        targetType: ArchiveTargetType?,
    ): List<ArchiveSearchHit> =
        try {
            archiveSearchIndexPort.search(text, size, filter, targetType)
        } catch (e: IllegalStateException) {
            log.warn("아카이브 검색 엔진 호출 실패.", e)
            throw CustomException(ArchiveExceptionType.SEARCH_FAILED)
        }

    private fun verified(hits: List<ArchiveSearchHit>): List<ArchiveSearchItem> {
        val today = LocalDate.now(clock)
        val links =
            idolglowArticleRepository
                .findArchivedLinksByIdIn(idsOf(hits, ArchiveTargetType.ARTICLE))
                .associateBy { it.articleId }
        val schoolIds = archiveSchoolRepository.findPublishedIds(idsOf(hits, ArchiveTargetType.SCHOOL))
        val places =
            archiveGuidePlaceRepository
                .findPublishedByIdIn(idsOf(hits, ArchiveTargetType.GUIDE_PLACE))
                .associateBy { it.id }
        return hits.mapNotNull { hit ->
            when (hit.targetType) {
                ArchiveTargetType.ARTICLE ->
                    links[hit.targetId]?.let { ArchiveSearchItem.article(hit, it, it.isPublishedOn(today)) }
                ArchiveTargetType.SCHOOL -> hit.takeIf { it.targetId in schoolIds }?.let(ArchiveSearchItem::school)
                ArchiveTargetType.GUIDE_PLACE -> places[hit.targetId]?.let { ArchiveSearchItem.place(hit, it) }
            }
        }
    }

    private fun idsOf(
        hits: List<ArchiveSearchHit>,
        type: ArchiveTargetType,
    ): List<Long> = hits.filter { it.targetType == type }.map { it.targetId }

    companion object {
        private val QUERY_LENGTH: IntRange = 1..100
        private const val VISITOR_FETCH_FACTOR: Int = 2
        private const val VISITOR_FETCH_MAX: Int = 100
    }
}
