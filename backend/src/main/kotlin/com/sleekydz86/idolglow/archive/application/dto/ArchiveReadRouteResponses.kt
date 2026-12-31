package com.sleekydz86.idolglow.archive.application.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(description = "안내 장소 종류별 읽기 경로")
data class ArchiveReadRouteResponse(
    val kind: String,
    @field:Schema(description = "ORIGINAL 원본 표, PROJECTION 조회용 표")
    val source: String,
    @field:Schema(description = "바뀐 횟수")
    val version: Long,
    val changedAt: LocalDateTime?,
)

@Schema(description = "원본과 조회용 데이터의 차이 한 건")
data class ArchivePlaceDifference(
    val placeId: Long,
    @field:Schema(description = "MISSING, WRONGLY_DELETED, VERSION, INVALID_CONTENT, CONTENT, NOT_HIDDEN, NOT_DELETED")
    val reason: String,
    @field:Schema(description = "내용이 다를 때 다른 칸 이름")
    val fields: List<String>,
    @field:Schema(description = "차이가 생긴 시각. 알 수 없으면 비어 있음")
    val since: LocalDateTime?,
)

data class ArchivePlaceDifferenceCount(
    val reason: String,
    val count: Int,
)

@Schema(description = "안내 장소 원본과 조회용 데이터 대조 결과")
data class ArchivePlaceReconciliationResponse(
    val kind: String,
    val originals: Int,
    val published: Int,
    val same: Int,
    val different: Int,
    val counts: List<ArchivePlaceDifferenceCount>,
    @field:Schema(description = "차이 목록. 최대 100건")
    val differences: List<ArchivePlaceDifference>,
)

@Schema(description = "조회용 데이터 채우기 결과")
data class ArchivePlaceBackfillResponse(
    val kind: String,
    val targets: Int,
    val changed: Int,
    val unchanged: Int,
    val failedPlaceIds: List<Long>,
    val elapsedMillis: Long,
)

@Schema(description = "읽기 경로 변경 결과")
data class ArchiveReadSwitchResponse(
    val route: ArchiveReadRouteResponse,
    val changed: Boolean,
    @field:Schema(description = "조회용 표로 전환한 뒤 다시 대조한 결과. 복귀나 변경이 없을 때는 비어 있음")
    val reconciliation: ArchivePlaceReconciliationResponse?,
)

@Schema(description = "읽기 경로 변경 기록")
data class ArchiveReadSwitchHistoryResponse(
    val auditId: Long,
    val adminUserId: Long,
    val actionCode: String,
    val kind: String,
    val from: String,
    val to: String,
    val version: Long,
    val reason: String,
    val changedAt: String,
)
