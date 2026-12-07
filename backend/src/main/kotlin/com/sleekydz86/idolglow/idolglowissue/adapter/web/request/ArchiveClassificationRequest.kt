package com.sleekydz86.idolglow.idolglowissue.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank

@Schema(description = "기사의 아카이브 분류 요청")
data class ArchiveClassificationRequest(
    @field:NotBlank
    @field:Schema(description = "아카이브 묶음. news, travel, glow, guide", example = "travel")
    val group: String,
    @field:Schema(description = "하위 메뉴. travel, glow 는 반드시 넣고 news, guide 는 넣지 않음", example = "mustEat")
    val subMenu: String? = null,
    @field:Schema(description = "회원 전용 여부. 넣지 않으면 아님")
    val membersOnly: Boolean? = null,
)
