package com.sleekydz86.idolglow.archive.adapter.web.request

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "공개 상태 변경 요청")
data class ArchiveContentStatusRequest(
    @field:Schema(description = "DRAFT, PUBLISHED, HIDDEN")
    val status: String? = null,
)
