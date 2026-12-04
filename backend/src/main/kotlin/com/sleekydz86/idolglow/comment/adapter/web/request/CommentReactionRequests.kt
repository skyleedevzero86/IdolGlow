package com.sleekydz86.idolglow.comment.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank

@Schema(description = "댓글 평가 요청. 원하는 결과 상태를 보냅니다.")
data class SetCommentReactionRequest(
    @field:NotBlank
    @field:Schema(description = "LIKE, DISLIKE, NONE 중 하나", example = "LIKE")
    val reaction: String,
)

@Schema(description = "댓글 신고 요청")
data class ReportCommentRequest(
    @field:Schema(description = "신고 사유. 앞뒤 공백을 뺀 뒤 200자 이하, 비워도 됩니다.", example = "욕설이 있어요")
    val reason: String? = null,
)
