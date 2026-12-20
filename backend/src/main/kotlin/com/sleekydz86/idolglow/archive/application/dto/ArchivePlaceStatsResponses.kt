package com.sleekydz86.idolglow.archive.application.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@Schema(description = "안내 장소에 연결한 상품")
data class ArchivePlaceProductResponse(
    val productId: Long,
    val name: String,
    @field:Schema(description = "판매 상태. BEFORE_SALE, ON_SALE, SALE_ENDED")
    val saleStatus: String,
)

@Schema(description = "안내 장소 한 곳의 실제 기록 집계. 연결 상품이 없거나 기록이 없으면 빈 값")
data class ArchivePlaceStatResponse(
    val placeId: Long,
    val code: String,
    @field:Schema(description = "연결 상품 후기 평균. 후기가 없으면 null")
    val rating: BigDecimal?,
    @field:Schema(description = "연결 상품 후기 수 합. 숨긴 후기와 탈퇴 회원 후기는 빼고 셈")
    val reviewCount: Long,
    @field:Schema(description = "결제를 마친 확정 예약 수. 없으면 null")
    val bookedCount: Long?,
    @field:Schema(description = "판매 중 연결 상품의 진행 중 이벤트 할인율 중 가장 큰 값. 없으면 null")
    val discountPercent: Int?,
)

@Schema(description = "한 종류의 안내 장소 실제 기록 집계")
data class ArchivePlaceStatsResponse(
    @field:Schema(description = "연결된 서로 다른 상품 후기의 평균. 후기가 없으면 null")
    val rating: BigDecimal?,
    val reviewCount: Long,
    val places: List<ArchivePlaceStatResponse>,
)

@Schema(description = "연결 상품의 최근 후기. 작성자 이름은 내보내지 않음")
data class ArchivePlaceReviewResponse(
    val reviewId: Long,
    val placeCode: String,
    val rating: Int,
    val content: String,
    val writtenAt: LocalDateTime,
    @field:Schema(description = "예약을 마친 회원이 쓴 후기이면 참")
    val verifiedPurchase: Boolean,
)

@Schema(description = "화면 언어 기준 인기 순위의 한 칸")
data class ArchivePlaceRankingItem(
    val placeId: Long,
    val code: String,
    @field:Schema(description = "최근 30일 이 언어 화면의 열람 수")
    val views: Long,
)

@Schema(description = "화면 언어 기준 인기 순위. 기록이 적으면 COLLECTING 이고 순위를 만들지 않음")
data class ArchivePlaceRankingResponse(
    val locale: String,
    @field:Schema(description = "READY 또는 COLLECTING")
    val status: String,
    @field:Schema(description = "이 언어 열람 기록을 처음 남긴 날. 기록이 없으면 null")
    val recordingSince: LocalDate?,
    @field:Schema(description = "최근 30일 이 언어 화면의 열람 수 합")
    val totalViews: Long,
    val places: List<ArchivePlaceRankingItem>,
) {
    companion object {
        const val READY = "READY"
        const val COLLECTING = "COLLECTING"
    }
}
