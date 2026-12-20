package com.sleekydz86.idolglow.productpackage.reservation.adapter.web.request

import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Positive
import java.math.BigDecimal

@Schema(description = "예약 생성 요청 DTO")
data class CreateReservationRequest(
    @field:Schema(description = "예약 슬롯 ID", example = "5")
    @field:Positive
    val reservationSlotId: Long,
    @field:Schema(description = "결제 총액", example = "300000.00")
    @field:NotNull
    @field:Positive
    var totalPrice: BigDecimal,
    @field:Schema(description = "인원 또는 개수. 비우면 1. 1 이상 상품의 1인 최대 이하", example = "2")
    val quantity: Int? = null,
    @field:Schema(description = "쓸 발급 쿠폰 번호. 비우면 쿠폰 없이 예약", example = "12")
    @field:Positive
    val userCouponId: Long? = null,
)

fun CreateReservationRequest.toCommand(
    userId: Long,
    productId: Long,
): CreateReservationCommand =
    CreateReservationCommand(
        productId = productId,
        reservationSlotId = reservationSlotId,
        userId = userId,
        totalPrice = totalPrice,
        quantity = quantity ?: 1,
        userCouponId = userCouponId,
    )
