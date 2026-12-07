package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType

data class ArchiveCourseFaq(
    val question: String,
    val answer: String,
) {
    init {
        ArchiveCourseRules.check(ArchiveCourseRules.codePoints(question) in 1..ArchiveCourseRules.LINE_MAX)
        ArchiveCourseRules.check(ArchiveCourseRules.codePoints(answer) in 1..ArchiveCourseRules.ANSWER_MAX)
    }
}

data class ArchiveCoursePlace(
    val capacity: String,
    val classTime: String,
    val place: String,
    val supplies: String,
) {
    init {
        listOf(capacity, classTime, place, supplies).forEach {
            ArchiveCourseRules.check(ArchiveCourseRules.codePoints(it) in 1..ArchiveCourseRules.LINE_MAX)
        }
    }
}

data class ArchiveCourseDraft(
    val fee: Long,
    val place: ArchiveCoursePlace,
    val intro: String,
    val weeks: List<String>,
    val cautions: List<String>,
    val tips: List<String>,
    val faqs: List<ArchiveCourseFaq>,
) {
    init {
        ArchiveCourseRules.check(fee in ArchiveCourseRules.FEE_RANGE)
        ArchiveCourseRules.check(ArchiveCourseRules.codePoints(intro) <= ArchiveCourseRules.INTRO_MAX)
        ArchiveCourseRules.check(weeks.size in 1..ArchiveCourseRules.WEEK_MAX)
        ArchiveCourseRules.check(cautions.size <= ArchiveCourseRules.LIST_MAX)
        ArchiveCourseRules.check(tips.size <= ArchiveCourseRules.LIST_MAX)
        ArchiveCourseRules.check(faqs.size <= ArchiveCourseRules.LIST_MAX)
        (weeks + cautions + tips).forEach {
            ArchiveCourseRules.check(ArchiveCourseRules.codePoints(it) in 1..ArchiveCourseRules.LINE_MAX)
        }
    }
}

object ArchiveCourseRules {
    const val LINE_MAX = 200
    const val ANSWER_MAX = 1_000
    const val INTRO_MAX = 20_000
    const val WEEK_MAX = 24
    const val LIST_MAX = 20
    private const val FEE_MAX = 2_000_000_000L
    val FEE_RANGE: LongRange = 0L..FEE_MAX

    fun codePoints(value: String): Int = value.codePointCount(0, value.length)

    fun check(valid: Boolean) {
        if (!valid) throw CustomException(ArchiveExceptionType.COURSE_INVALID)
    }
}
