package com.sleekydz86.idolglow.archive.adapter.web.request

import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolOptions
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTermInput
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTexts
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import java.time.LocalDate

@Schema(description = "학교의 학기 요청")
data class ArchiveSchoolTermRequest(
    @field:NotNull
    @field:Schema(description = "연도. 2000 이상 2100 이하", example = "2027")
    val year: Int?,
    @field:NotBlank
    @field:Schema(description = "계절. spring, summer, fall, winter", example = "spring")
    val season: String?,
    @field:NotNull
    val startsAt: LocalDate?,
    @field:NotNull
    @field:Schema(description = "종료일. 시작일과 같거나 뒤")
    val endsAt: LocalDate?,
) {
    fun toInput(): ArchiveSchoolTermInput = ArchiveSchoolTermInput(year!!, season!!, startsAt!!, endsAt!!)
}

@Schema(description = "아카이브 학교 등록/수정 요청")
data class ArchiveSchoolRequest(
    @field:NotBlank
    @field:Schema(description = "이름. 앞뒤 공백을 뺀 1~120자, 코드 포인트 기준")
    val name: String?,
    @field:NotBlank
    @field:Schema(description = "지역. seoul, busan, incheon, daegu, jeonju", example = "seoul")
    val region: String?,
    @field:NotBlank
    @field:Schema(description = "과정 종류. regular, short", example = "regular")
    val course: String?,
    @field:NotBlank
    @field:Schema(description = "수업 시간대. morning, both, afternoon", example = "morning")
    val classTime: String?,
    @field:NotNull
    @field:Schema(description = "등록금. 0 이상 2,000,000,000 이하의 정수, 원")
    val tuition: Long?,
    @field:NotNull
    @field:Schema(description = "신청 수수료. 0 이상 2,000,000,000 이하의 정수, 원")
    val applicationFee: Long?,
    @field:NotNull
    val applyStartsAt: LocalDate?,
    @field:NotNull
    @field:Schema(description = "신청 마감일. 시작일과 같거나 뒤")
    val applyEndsAt: LocalDate?,
    @field:Valid
    @field:NotNull
    @field:Schema(description = "학기. 1개 이상 12개 이하, 같은 연도와 계절은 하나만")
    val terms: List<ArchiveSchoolTermRequest>?,
    @field:Schema(description = "혜택. housing, earlyApply, consult, payment")
    val perks: List<String>? = null,
    @field:Schema(description = "특징. dormitory, certified, excellent, online")
    val features: List<String>? = null,
    @field:Schema(description = "수수료 혜택. noFee, feeDiscount, tuitionDiscount")
    val benefits: List<String>? = null,
    @field:NotNull
    @field:Schema(description = "이미지 주소. 1개 이상 10개 이하, 주소 하나는 500자 이하")
    val imageUrls: List<String>?,
    @field:Schema(description = "제휴 여부. 넣지 않으면 아님")
    val partner: Boolean? = null,
    @field:Schema(description = "소개, 마크다운. 20,000자 이하")
    val intro: String? = null,
    @field:Schema(description = "교육 과정, 마크다운. 20,000자 이하")
    val curriculum: String? = null,
    @field:Schema(description = "장점, 마크다운. 20,000자 이하")
    val strengths: String? = null,
    @field:Schema(description = "주의사항, 마크다운. 20,000자 이하")
    val cautions: String? = null,
) {
    fun toInput(): ArchiveSchoolInput =
        ArchiveSchoolInput(
            name = name!!,
            region = region!!,
            course = course!!,
            classTime = classTime!!,
            tuition = tuition!!,
            applicationFee = applicationFee!!,
            applyStartsAt = applyStartsAt!!,
            applyEndsAt = applyEndsAt!!,
            terms = terms!!.map { it.toInput() },
            options = ArchiveSchoolOptions(perks.orEmpty(), features.orEmpty(), benefits.orEmpty()),
            imageUrls = imageUrls!!,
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
