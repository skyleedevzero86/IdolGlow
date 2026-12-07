package com.sleekydz86.idolglow.archive.application.dto

import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDetail
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "아카이브 추천 강좌의 질문과 답")
data class ArchiveCourseFaqResponse(
    @field:Schema(description = "질문")
    val question: String,
    @field:Schema(description = "답")
    val answer: String,
)

@Schema(description = "아카이브 추천 강좌 상세")
data class ArchiveCourseResponse(
    @field:Schema(description = "기사 번호", example = "12")
    val articleId: Long,
    @field:Schema(description = "수강료(원)", example = "60000")
    val fee: Long,
    @field:Schema(description = "정원", example = "12명")
    val capacity: String,
    @field:Schema(description = "시간", example = "매주 토요일 14:00~16:00")
    val classTime: String,
    @field:Schema(description = "장소", example = "서울 성수동 스튜디오")
    val place: String,
    @field:Schema(description = "준비물", example = "편한 옷과 운동화")
    val supplies: String,
    @field:Schema(description = "소개. 마크다운")
    val intro: String,
    @field:Schema(description = "주차별 구성")
    val weeks: List<String>,
    @field:Schema(description = "주의사항")
    val cautions: List<String>,
    @field:Schema(description = "팁")
    val tips: List<String>,
    @field:Schema(description = "자주 묻는 질문")
    val faqs: List<ArchiveCourseFaqResponse>,
) {
    companion object {
        fun from(detail: ArchiveCourseDetail): ArchiveCourseResponse =
            ArchiveCourseResponse(
                articleId = detail.articleId,
                fee = detail.fee,
                capacity = detail.capacity,
                classTime = detail.classTime,
                place = detail.place,
                supplies = detail.supplies,
                intro = detail.intro,
                weeks = detail.weeks,
                cautions = detail.cautions,
                tips = detail.tips,
                faqs = detail.faqs.map { ArchiveCourseFaqResponse(it.question, it.answer) },
            )
    }
}
