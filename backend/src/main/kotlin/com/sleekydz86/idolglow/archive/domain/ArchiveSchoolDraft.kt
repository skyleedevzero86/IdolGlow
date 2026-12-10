package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import java.time.LocalDate

data class ArchiveSchoolTermDraft(
    val year: Int,
    val season: ArchiveSchoolSeason,
    val startsAt: LocalDate,
    val endsAt: LocalDate,
) {
    init {
        ArchiveSchoolRules.check(year in ArchiveSchoolRules.YEAR_RANGE)
        ArchiveSchoolRules.check(!endsAt.isBefore(startsAt))
    }
}

data class ArchiveSchoolTexts(
    val intro: String,
    val curriculum: String,
    val strengths: String,
    val cautions: String,
) {
    init {
        listOf(intro, curriculum, strengths, cautions).forEach {
            ArchiveSchoolRules.check(ArchiveSchoolRules.codePoints(it) <= ArchiveSchoolRules.TEXT_MAX)
        }
    }
}

data class ArchiveSchoolOptions(
    val perks: List<String>,
    val features: List<String>,
    val benefits: List<String>,
) {
    init {
        ArchiveSchoolRules.check(ArchiveSchoolOptionCodes.PERKS.containsAll(perks))
        ArchiveSchoolRules.check(ArchiveSchoolOptionCodes.FEATURES.containsAll(features))
        ArchiveSchoolRules.check(ArchiveSchoolOptionCodes.BENEFITS.containsAll(benefits))
        listOf(perks, features, benefits).forEach { ArchiveSchoolRules.check(it.distinct().size == it.size) }
    }
}

data class ArchiveSchoolDraft(
    val name: String,
    val region: ArchiveSchoolRegion,
    val course: ArchiveSchoolCourse,
    val classTime: ArchiveSchoolClassTime,
    val tuition: Long,
    val applicationFee: Long,
    val applyStartsAt: LocalDate,
    val applyEndsAt: LocalDate,
    val terms: List<ArchiveSchoolTermDraft>,
    val options: ArchiveSchoolOptions,
    val imageUrls: List<String>,
    val partner: Boolean,
    val texts: ArchiveSchoolTexts,
) {
    init {
        ArchiveSchoolRules.check(name == name.trim())
        ArchiveSchoolRules.check(ArchiveSchoolRules.codePoints(name) in 1..ArchiveSchoolRules.NAME_MAX)
        ArchiveSchoolRules.check(tuition in ArchiveSchoolRules.MONEY_RANGE)
        ArchiveSchoolRules.check(applicationFee in ArchiveSchoolRules.MONEY_RANGE)
        ArchiveSchoolRules.check(!applyEndsAt.isBefore(applyStartsAt))
        ArchiveSchoolRules.check(terms.size in 1..ArchiveSchoolRules.TERM_MAX)
        ArchiveSchoolRules.check(terms.distinctBy { it.year to it.season }.size == terms.size)
        ArchiveSchoolRules.check(imageUrls.size in 1..ArchiveSchoolRules.IMAGE_MAX)
        ArchiveSchoolRules.check(imageUrls.all { it.isNotBlank() && it.length <= ArchiveSchoolRules.IMAGE_URL_MAX })
    }
}

object ArchiveSchoolRules {
    const val NAME_MAX = 120
    const val TERM_MAX = 12
    const val IMAGE_MAX = 10
    const val IMAGE_URL_MAX = 500
    const val TEXT_MAX = 20_000
    private const val MONEY_MAX = 2_000_000_000L
    private const val YEAR_MIN = 2000
    private const val YEAR_MAX = 2100
    val MONEY_RANGE: LongRange = 0L..MONEY_MAX
    val YEAR_RANGE: IntRange = YEAR_MIN..YEAR_MAX

    fun codePoints(value: String): Int = value.codePointCount(0, value.length)

    fun check(valid: Boolean) {
        if (!valid) throw CustomException(ArchiveExceptionType.SCHOOL_INVALID)
    }
}
