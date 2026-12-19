package com.sleekydz86.idolglow.archive.application.dto

import com.sleekydz86.idolglow.archive.domain.ArchiveSchool
import com.sleekydz86.idolglow.archive.domain.ArchiveSchoolTerm
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDate

@Schema(description = "학교의 학기")
data class ArchiveSchoolTermResponse(
    val year: Int,
    @field:Schema(description = "계절. spring, summer, fall, winter")
    val season: String,
    val startsAt: LocalDate,
    val endsAt: LocalDate,
) {
    companion object {
        fun from(term: ArchiveSchoolTerm): ArchiveSchoolTermResponse =
            ArchiveSchoolTermResponse(term.year, term.season.code, term.startsAt, term.endsAt)
    }
}

@Schema(description = "아카이브 학교")
data class ArchiveSchoolResponse(
    val id: Long,
    val name: String,
    @field:Schema(description = "지역. seoul, busan, incheon, daegu, jeonju")
    val region: String,
    @field:Schema(description = "과정 종류. regular, short")
    val course: String,
    @field:Schema(description = "수업 시간대. morning, both, afternoon")
    val classTime: String,
    @field:Schema(description = "등록금, 원")
    val tuition: Long,
    @field:Schema(description = "신청 수수료, 원")
    val applicationFee: Long,
    val applyStartsAt: LocalDate,
    val applyEndsAt: LocalDate,
    @field:Schema(description = "신청 상태. 오늘 서울 날짜로 계산함. upcoming, open, closed")
    val status: String,
    val terms: List<ArchiveSchoolTermResponse>,
    val perks: List<String>,
    val features: List<String>,
    val benefits: List<String>,
    val imageUrls: List<String>,
    val partner: Boolean,
    @field:Schema(description = "소개, 마크다운")
    val intro: String,
    @field:Schema(description = "교육 과정, 마크다운")
    val curriculum: String,
    @field:Schema(description = "장점, 마크다운")
    val strengths: String,
    @field:Schema(description = "주의사항, 마크다운")
    val cautions: String,
    @field:Schema(description = "내용이 바뀔 때마다 1씩 커지는 수")
    val version: Long,
    @field:Schema(description = "공개 상태. DRAFT, PUBLISHED, HIDDEN. 회원 화면에는 PUBLISHED 만 나옴")
    val contentStatus: String,
) {
    companion object {
        fun from(
            school: ArchiveSchool,
            today: LocalDate,
        ): ArchiveSchoolResponse =
            ArchiveSchoolResponse(
                id = school.id,
                name = school.name,
                region = school.region.code,
                course = school.course.code,
                classTime = school.classTime.code,
                tuition = school.tuition,
                applicationFee = school.applicationFee,
                applyStartsAt = school.applyStartsAt,
                applyEndsAt = school.applyEndsAt,
                status = school.statusOn(today).code,
                terms = school.terms.map(ArchiveSchoolTermResponse::from),
                perks = school.perks,
                features = school.features,
                benefits = school.benefits,
                imageUrls = school.imageUrls,
                partner = school.partner,
                intro = school.intro,
                curriculum = school.curriculum,
                strengths = school.strengths,
                cautions = school.cautions,
                version = school.version,
                contentStatus = school.status.name,
            )
    }
}

@Schema(description = "아카이브 학교 목록")
data class ArchiveSchoolPageResponse(
    val items: List<ArchiveSchoolResponse>,
    val totalCount: Long,
    val page: Int,
    val size: Int,
)
