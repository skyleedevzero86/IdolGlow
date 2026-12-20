package com.sleekydz86.idolglow.archive.application

import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceRankingItem
import com.sleekydz86.idolglow.archive.application.dto.ArchivePlaceRankingResponse
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceKind
import com.sleekydz86.idolglow.archive.domain.ArchiveGuidePlaceRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRepository
import com.sleekydz86.idolglow.archive.domain.ArchivePlaceViewRules
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import org.springframework.stereotype.Service
import java.time.Clock
import java.time.LocalDate

@Service
class ArchivePlaceViewService(
    private val archiveGuidePlaceRepository: ArchiveGuidePlaceRepository,
    private val archivePlaceViewRepository: ArchivePlaceViewRepository,
    private val archivePlaceViewGuard: ArchivePlaceViewGuard,
) {
    internal var clock: Clock = Clock.system(IdolGlowDateTimes.ZONE)

    fun record(
        placeId: Long,
        rawLocale: String?,
        visitorKey: String,
    ): Boolean {
        val locale = localeOf(rawLocale)
        val place = archiveGuidePlaceRepository.findById(placeId)
        if (place == null || !place.published) throw CustomException(ArchiveExceptionType.GUIDE_PLACE_NOT_FOUND)
        val today = today()
        if (!archivePlaceViewGuard.firstToday(visitorKey, placeId, locale, today)) return false
        archivePlaceViewRepository.increment(today, placeId, locale)
        return true
    }

    fun ranking(
        rawKind: String?,
        rawLocale: String?,
    ): ArchivePlaceRankingResponse {
        val kind = ArchiveGuidePlaceKind.parse(rawKind)
        val locale = localeOf(rawLocale)
        val from = ArchivePlaceViewRules.windowStart(today())
        val total = archivePlaceViewRepository.totalViews(kind, locale, from)
        val since = archivePlaceViewRepository.firstViewDate(kind, locale)
        if (total < ArchivePlaceViewRules.MIN_VIEWS) {
            return ArchivePlaceRankingResponse(
                locale,
                ArchivePlaceRankingResponse.COLLECTING,
                since,
                total,
                emptyList(),
            )
        }
        val top = archivePlaceViewRepository.topPlaces(kind, locale, from, ArchivePlaceViewRules.TOP_SIZE)
        val codes =
            archiveGuidePlaceRepository
                .findPublishedByIdIn(top.map { it.placeId })
                .associate { it.id to it.code }
        val items =
            top.mapNotNull { row ->
                codes[row.placeId]?.let { ArchivePlaceRankingItem(row.placeId, it, row.views) }
            }
        return ArchivePlaceRankingResponse(locale, ArchivePlaceRankingResponse.READY, since, total, items)
    }

    private fun localeOf(raw: String?): String =
        ArchivePlaceViewRules.localeOrNull(raw) ?: throw CustomException(ArchiveExceptionType.GUIDE_PLACE_INVALID)

    private fun today(): LocalDate = LocalDate.now(clock)
}
