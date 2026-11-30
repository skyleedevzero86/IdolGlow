package com.sleekydz86.idolglow.wish.application.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

enum class WishKind {
    PRODUCT,
    SLOT,
    EVENT_INFO,
    LUCKY_DRAW,
}

data class WishGalleryRow(
    val kind: WishKind,
    val wishId: Long,
    val wishedAt: LocalDateTime,
    val productId: Long?,
    val slotId: Long?,
    val luckyDrawId: Long? = null,
)

@Schema(description = "나의 Glow 갤러리 한 칸")
data class WishGalleryItem(
    @field:Schema(description = "찜 종류, PRODUCT 상품, SLOT 시간 칸, EVENT_INFO 공연, LUCKY_DRAW 응모 행사")
    val kind: WishKind,
    @field:Schema(description = "찜 번호, 종류마다 따로 늘어남")
    val wishId: Long,
    @field:Schema(description = "찜한 시각")
    val wishedAt: LocalDateTime,
    @field:Schema(description = "상품 번호. 공연·응모 행사 찜은 null")
    val productId: Long?,
    @field:Schema(description = "상품 이름. 공연·응모 행사 찜은 null")
    val productName: String?,
    @field:Schema(description = "카드 이미지 주소, 없으면 null")
    val thumbnailUrl: String?,
    @field:Schema(description = "상품 최저가. 공연·응모 행사 찜은 null")
    val minPrice: BigDecimal?,
    @field:Schema(description = "태그 최대 3개")
    val tagNames: List<String>,
    @field:Schema(description = "판매·예약·공연·응모가 끝났는지. 끝났으면 새로 찜할 수 없음")
    val ended: Boolean,
    val slotId: Long?,
    val reservationDate: LocalDate?,
    val startTime: LocalTime?,
    val endTime: LocalTime?,
    @field:Schema(description = "공연 키 출처:콘텐츠ID. 공연 찜만", example = "KOPIS_PBLPRFR:PF307659")
    val eventKey: String? = null,
    @field:Schema(description = "공연 제목 또는 응모 행사 제목")
    val title: String? = null,
    @field:Schema(description = "공연 시작일. 공연 찜만")
    val startDate: LocalDate? = null,
    @field:Schema(description = "공연 종료일. 공연 찜만")
    val endDate: LocalDate? = null,
    @field:Schema(description = "응모 행사 번호. 응모 행사 찜만")
    val luckyDrawId: Long? = null,
    @field:Schema(description = "경품 이름. 응모 행사 찜만")
    val prizeName: String? = null,
    @field:Schema(description = "응모 마감 시각. 응모 행사 찜만")
    val entryEndsAt: LocalDateTime? = null,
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

@Schema(description = "여러 카드의 찜 상태")
data class WishStatusesResponse(
    @field:Schema(description = "찜한 상품 번호")
    val wishedProductIds: List<Long>,
    @field:Schema(description = "판매나 예약이 끝난 상품 번호")
    val endedProductIds: List<Long>,
    @field:Schema(description = "찜한 공연 키")
    val wishedEventKeys: List<String>,
    @field:Schema(description = "찜한 응모 행사 번호")
    val wishedLuckyDrawIds: List<Long>,
    @field:Schema(description = "응모가 끝난 응모 행사 번호")
    val endedLuckyDrawIds: List<Long>,
)
