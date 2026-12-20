package com.sleekydz86.idolglow.archive.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "안내 장소 열람 기록 요청")
data class ArchivePlaceViewRequest(
    @field:Schema(description = "화면 언어. ko, en, ja, zh 중 하나", example = "en")
    val locale: String?,
)
