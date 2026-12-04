package com.sleekydz86.idolglow.productpackage.product.adapter.web.request

import com.sleekydz86.idolglow.productpackage.product.application.dto.CreateProductCommand
import com.sleekydz86.idolglow.productpackage.product.application.dto.ProductLocationPayload
import com.sleekydz86.idolglow.productpackage.product.domain.dto.TourAttractionPickPayload
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.PositiveOrZero
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Schema(description = "상품 생성 요청 DTO")
data class CreateProductRequest(
    @field:NotBlank
    @field:Schema(description = "상품명", example = "성수 글로우 메이크업 패키지")
    val name: String,
    @field:NotBlank
    @field:Schema(description = "상품 설명", example = "헤어 스타일링과 메이크업이 포함된 상품입니다.")
    val description: String,
    @field:Schema(description = "상품 기본가(원, 옵션 합과 별도). 0 가능.", example = "10000.00")
    @field:PositiveOrZero
    val basePrice: BigDecimal = BigDecimal.ZERO,
    @field:Schema(description = "예약 시작 날짜", example = "2026-04-01")
    val slotStartDate: LocalDate? = null,
    @field:Schema(description = "예약 종료 날짜", example = "2026-04-30")
    val slotEndDate: LocalDate? = null,
    @field:Schema(description = "슬롯 시작 시각(시)", example = "9")
    val slotStartHour: Int = 9,
    @field:Schema(description = "슬롯 종료 시각(시)", example = "16")
    val slotEndHour: Int = 16,
    @field:Schema(description = "슬롯 시작 시각(HH:mm)", example = "09:00")
    val slotStartTime: String? = null,
    @field:Schema(description = "슬롯 종료 시각(HH:mm)", example = "16:00")
    val slotEndTime: String? = null,
    @field:Schema(description = "연결할 옵션 ID 목록", example = "[1, 2]")
    val optionIds: List<Long> = emptyList(),
    @field:Schema(description = "태그명 목록", example = "[\"글로우\", \"메이크업\"]")
    val tagNames: List<String> = emptyList(),
    @field:Schema(description = "상품 위치 정보")
    val location: ProductLocationPayload? = null,
    @field:Schema(description = "저장할 Tour 관광지 다중 선택")
    val tourAttractionPicks: List<TourAttractionPickPayload> = emptyList(),
    @field:Schema(description = "이벤트(예약 판매) 설정. 없으면 이벤트를 끈다")
    val event: ProductEventSaleRequest? = null,
    @field:Schema(
        description = "판매 시작 일시(서울, 분 단위). 판매 종료 일시와 함께 넣거나 둘 다 비운다. 비우면 늘 판매 중",
        example = "2026-11-01T00:00",
    )
    val saleStartsAt: LocalDateTime? = null,
    @field:Schema(description = "판매 종료 일시(서울, 분 단위). 이 시각 뒤 1분까지 구매를 받는다", example = "2026-12-01T01:00")
    val saleEndsAt: LocalDateTime? = null,
    @field:Schema(description = "시간 칸마다 허용 인원 1~10000. 비우면 등록 때 1, 수정 때 그대로", example = "20")
    val slotCapacity: Int? = null,
    @field:Schema(description = "한 회원 최대 인원 1~허용 인원. 비우면 등록 때 4 와 허용 인원 중 작은 값, 수정 때 그대로", example = "4")
    val perMemberLimit: Int? = null,
    @field:Schema(
        description = "주의사항 글. 앞뒤 공백을 뺀 2000자 이하, 코드 포인트 기준. 비우거나 빼면 주의사항 없음, 수정 때도 지운다",
        example = "촬영 30분 전까지 도착해 주세요.",
    )
    val precautions: String? = null,
)

fun CreateProductRequest.toCommand(): CreateProductCommand =
    CreateProductCommand(
        name = name,
        description = description,
        basePrice = basePrice,
        slotStartDate = slotStartDate,
        slotEndDate = slotEndDate,
        slotStartTime = parseTimeOrNull(slotStartTime) ?: LocalTime.of(slotStartHour, 0),
        slotEndTime = parseTimeOrNull(slotEndTime) ?: LocalTime.of(slotEndHour, 0),
        optionIds = optionIds,
        tagNames = tagNames,
        location = location,
        tourAttractionPicks = tourAttractionPicks,
        event = event?.toInput(),
        saleStartsAt = saleStartsAt,
        saleEndsAt = saleEndsAt,
        slotCapacity = slotCapacity,
        perMemberLimit = perMemberLimit,
        precautions = precautions,
    )

private fun parseTimeOrNull(value: String?): LocalTime? {
    val trimmed = value?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        return null
    }
    return LocalTime.parse(trimmed)
}
