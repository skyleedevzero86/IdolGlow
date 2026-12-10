package com.sleekydz86.idolglow.archive.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.archive.ArchiveExceptionType
import java.time.LocalDate

data class ArchiveSchoolTermInput(
    val year: Int,
    val season: String,
    val startsAt: LocalDate,
    val endsAt: LocalDate,
) {
    fun toDraft(): ArchiveSchoolTermDraft =
        ArchiveSchoolTermDraft(
            year = year,
            season = ArchiveSchoolSeason.fromCode(season) ?: throw invalidSchool(),
            startsAt = startsAt,
            endsAt = endsAt,
        )
}

data class ArchiveSchoolInput(
    val name: String,
    val region: String,
    val course: String,
    val classTime: String,
    val tuition: Long,
    val applicationFee: Long,
    val applyStartsAt: LocalDate,
    val applyEndsAt: LocalDate,
    val terms: List<ArchiveSchoolTermInput>,
    val options: ArchiveSchoolOptions,
    val imageUrls: List<String>,
    val partner: Boolean,
    val texts: ArchiveSchoolTexts,
) {
    fun toDraft(): ArchiveSchoolDraft =
        ArchiveSchoolDraft(
            name = name.trim(),
            region = ArchiveSchoolRegion.fromCode(region) ?: throw invalidSchool(),
            course = ArchiveSchoolCourse.fromCode(course) ?: throw invalidSchool(),
            classTime = ArchiveSchoolClassTime.fromCode(classTime) ?: throw invalidSchool(),
            tuition = tuition,
            applicationFee = applicationFee,
            applyStartsAt = applyStartsAt,
            applyEndsAt = applyEndsAt,
            terms = terms.map { it.toDraft() },
            options = options,
            imageUrls = imageUrls.map { it.trim() },
            partner = partner,
            texts = texts,
        )
}

private fun invalidSchool(): CustomException = CustomException(ArchiveExceptionType.SCHOOL_INVALID)
