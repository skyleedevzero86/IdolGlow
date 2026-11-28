package com.sleekydz86.idolglow.survey.domain.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(description = "설문 참여자 한 줄. 제출 한 건마다 한 줄")
data class SurveyParticipantResponse(
    val submissionId: Long,
    val userId: Long,
    @field:Schema(description = "연결된 소셜 계정 이름, 없으면 닉네임")
    val name: String,
    @field:Schema(description = "로그인 방식. 카카오, 네이버, 구글, 웹로그인")
    val accessLabel: String,
    val loginId: String,
    val submittedAt: LocalDateTime?,
)
