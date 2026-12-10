package com.sleekydz86.idolglow.archive.adapter.graphql

import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolOptions
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTermInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTexts
import com.sleekydz86.idolglow.global.adapter.graphql.toGraphQlLocalDate

data class ArchiveSchoolTermGraphQlInput(
    val year: Int,
    val season: String,
    val startsAt: String,
    val endsAt: String,
) {
    fun toInput(): ArchiveSchoolTermInput =
        ArchiveSchoolTermInput(
            year,
            season,
            startsAt.toGraphQlLocalDate("startsAt"),
            endsAt.toGraphQlLocalDate("endsAt"),
        )
}

data class ArchiveSchoolGraphQlInput(
    val name: String,
    val region: String,
    val course: String,
    val classTime: String,
    val tuition: Long,
    val applicationFee: Long,
    val applyStartsAt: String,
    val applyEndsAt: String,
    val terms: List<ArchiveSchoolTermGraphQlInput>,
    val perks: List<String>? = null,
    val features: List<String>? = null,
    val benefits: List<String>? = null,
    val imageUrls: List<String>,
    val partner: Boolean? = null,
    val intro: String? = null,
    val curriculum: String? = null,
    val strengths: String? = null,
    val cautions: String? = null,
) {
    fun toInput(): ArchiveSchoolInput =
        ArchiveSchoolInput(
            name = name,
            region = region,
            course = course,
            classTime = classTime,
            tuition = tuition,
            applicationFee = applicationFee,
            applyStartsAt = applyStartsAt.toGraphQlLocalDate("applyStartsAt"),
            applyEndsAt = applyEndsAt.toGraphQlLocalDate("applyEndsAt"),
            terms = terms.map { it.toInput() },
            options = ArchiveSchoolOptions(perks.orEmpty(), features.orEmpty(), benefits.orEmpty()),
            imageUrls = imageUrls,
            partner = partner ?: false,
            texts =
                ArchiveSchoolTexts(
                    intro = intro.orEmpty().trim(),
                    curriculum = curriculum.orEmpty().trim(),
                    strengths = strengths.orEmpty().trim(),
                    cautions = cautions.orEmpty().trim(),
                ),
        )
}
