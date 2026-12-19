package com.sleekydz86.idolglow.archive.application.dto

import io.swagger.v3.oas.annotations.media.Schema

@Schema(description = "이관 대조 한 행")
data class ArchiveImportRowResponse(
    val sourceKey: String,
    @field:Schema(description = "SCHOOL, GUIDE_PLACE, TEMPLATE_ARTICLE")
    val targetType: String,
    @field:Schema(description = "NEW, SAME, DIFFERENT, MISSING, INVALID, EXCLUDED")
    val verdict: String,
    val targetId: Long?,
    val title: String,
    @field:Schema(description = "판정 이유. 다른 칸 이름, BODY_MISSING, TARGET_DELETED 같은 값")
    val reason: String?,
    @field:Schema(description = "이 원본 키가 매핑 표에 이미 있는지")
    val mapped: Boolean,
)

@Schema(description = "판정별 건수")
data class ArchiveImportVerdictCount(
    val targetType: String,
    val verdict: String,
    val count: Int,
)

@Schema(description = "화면 파일 이관 대조 결과. DB 를 바꾸지 않음")
data class ArchiveImportReconciliationResponse(
    val source: String,
    @field:Schema(description = "이관 원본 묶음 SHA-256. 운영 변경 요청 payload 에 그대로 넣음")
    val bundleHash: String,
    val counts: List<ArchiveImportVerdictCount>,
    val rows: List<ArchiveImportRowResponse>,
)
