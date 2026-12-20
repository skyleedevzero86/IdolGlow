package com.sleekydz86.idolglow.archive.domain

import java.time.LocalDate

object ArchivePlaceViewRules {
    const val WINDOW_DAYS = 30L
    const val MIN_VIEWS = 30L
    const val TOP_SIZE = 10
    val LOCALES: Set<String> = setOf("ko", "en", "ja", "zh")

    fun localeOrNull(raw: String?): String? = raw?.trim()?.takeIf { it in LOCALES }

    fun windowStart(today: LocalDate): LocalDate = today.minusDays(WINDOW_DAYS - 1)
}

data class ArchivePlaceViewCount(
    val placeId: Long,
    val views: Long,
)

interface ArchivePlaceViewRepository {
    fun increment(
        date: LocalDate,
        placeId: Long,
        locale: String,
    )

    fun topPlaces(
        kind: ArchiveGuidePlaceKind,
        locale: String,
        from: LocalDate,
        limit: Int,
    ): List<ArchivePlaceViewCount>

    fun totalViews(
        kind: ArchiveGuidePlaceKind,
        locale: String,
        from: LocalDate,
    ): Long

    fun firstViewDate(
        kind: ArchiveGuidePlaceKind,
        locale: String,
    ): LocalDate?
}
