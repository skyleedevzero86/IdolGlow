package com.sleekydz86.idolglow.archive.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "안내 장소 읽기 경로 변경 요청")
data class ArchiveReadSwitchRequest(
    @field:Schema(description = "ORIGINAL 또는 PROJECTION")
    val source: String? = null,
    @field:Schema(description = "사유. 줄바꿈 없이 1~300자")
    val reason: String? = null,
)
