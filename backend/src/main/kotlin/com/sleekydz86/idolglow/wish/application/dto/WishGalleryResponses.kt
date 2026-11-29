package com.sleekydz86.idolglow.wish.application.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class WishKind {
    PRODUCT,
    SLOT,
}

data class WishGalleryRow(
    val kind: WishKind,
    val wishId: Long,
    val wishedAt: LocalDateTime,
    val productId: Long,
    val slotId: Long?,
)

@Schema(description = "나의 Glow 갤러리 한 칸")
data class WishGalleryItem(
    @field:Schema(description = "찜 종류, PRODUCT 상품 찜, SLOT 시간 칸 찜")
    val kind: WishKind,
    @field:Schema(description = "찜 번호, 종류마다 따로 늘어남")
    val wishId: Long,
    @field:Schema(description = "찜한 시각")
    val wishedAt: LocalDateTime,
    val productId: Long,
    val productName: String,
    @field:Schema(description = "상품 첫 이미지 주소, 없으면 null")
    val thumbnailUrl: String?,
    val minPrice: BigDecimal,
    @field:Schema(description = "태그 최대 3개")
    val tagNames: List<String>,
    @field:Schema(description = "판매나 예약이 끝났는지. 끝났으면 새로 찜할 수 없음")
    val ended: Boolean,
    val slotId: Long?,
    val reservationDate: LocalDate?,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
)

@Schema(description = "상품 하나의 찜 상태")
data class WishStatusResponse(
    @field:Schema(description = "상품 찜이 켜졌는지")
    val productWished: Boolean,
    @field:Schema(description = "찜한 이 상품의 시간 칸 번호")
    val wishedSlotIds: List<Long>,
    @field:Schema(description = "판매나 예약이 끝난 상품인지")
    val productEnded: Boolean,
)
