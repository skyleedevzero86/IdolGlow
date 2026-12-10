package com.sleekydz86.idolglow.archive.adapter.web.request

import com.sleekydz86.idolglow.archive.domain.ArchiveCourseDraft
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseFaq
import com.sleekydz86.idolglow.archive.domain.ArchiveCoursePlace
import com.sleekydz86.idolglow.archive.domain.ArchiveCourseRules
import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "아카이브 추천 강좌의 질문과 답")
data class ArchiveCourseFaqRequest(
    @field:Schema(description = "질문. 앞뒤 공백을 뺀 1~200자")
    val question: String? = null,
    @field:Schema(description = "답. 앞뒤 공백을 뺀 1~1000자")
    val answer: String? = null,
) {
    fun toFaq(): ArchiveCourseFaq = ArchiveCourseFaq(question.orEmpty().trim(), answer.orEmpty().trim())
}

@Schema(description = "아카이브 추천 강좌 상세 넣기·고치기")
data class ArchiveCourseRequest(
    @field:Schema(description = "수강료(원). 0 이상 2,000,000,000 이하", example = "60000")
    val fee: Long? = null,
    @field:Schema(description = "정원. 앞뒤 공백을 뺀 1~200자", example = "12명")
    val capacity: String? = null,
    @field:Schema(description = "시간. 앞뒤 공백을 뺀 1~200자", example = "매주 토요일 14:00~16:00")
    val classTime: String? = null,
    @field:Schema(description = "장소. 앞뒤 공백을 뺀 1~200자", example = "서울 성수동 스튜디오")
    val place: String? = null,
    @field:Schema(description = "준비물. 앞뒤 공백을 뺀 1~200자", example = "편한 옷과 운동화")
    val supplies: String? = null,
    @field:Schema(description = "소개. 마크다운, 20,000자 이하")
    val intro: String? = null,
    @field:Schema(description = "주차별 구성. 1~24개, 한 줄은 1~200자")
    val weeks: List<String?>? = null,
    @field:Schema(description = "주의사항. 0~20개, 한 줄은 1~200자")
    val cautions: List<String?>? = null,
    @field:Schema(description = "팁. 0~20개, 한 줄은 1~200자")
    val tips: List<String?>? = null,
    @field:Schema(description = "자주 묻는 질문. 0~20개")
    val faqs: List<ArchiveCourseFaqRequest?>? = null,
) {
    fun toDraft(): ArchiveCourseDraft {
        ArchiveCourseRules.check(fee != null)
        return ArchiveCourseDraft(
            fee = fee ?: 0L,
            place = ArchiveCoursePlace(trimmed(capacity), trimmed(classTime), trimmed(place), trimmed(supplies)),
            intro = trimmed(intro),
            weeks = weeks.orEmpty().map(::trimmed),
            cautions = cautions.orEmpty().map(::trimmed),
            tips = tips.orEmpty().map(::trimmed),
            faqs = faqs.orEmpty().map { (it ?: ArchiveCourseFaqRequest()).toFaq() },
        )
    }

    private fun trimmed(value: String?): String = value.orEmpty().trim()
}
