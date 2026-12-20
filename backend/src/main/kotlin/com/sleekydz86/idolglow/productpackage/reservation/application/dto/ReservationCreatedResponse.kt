package com.sleekydz86.idolglow.productpackage.reservation.application.dto

import com.sleekydz86.idolglow.payment.application.dto.PaymentResponse
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDateTime

@Schema(description = "예약 생성 응답 DTO")
data class ReservationCreatedResponse(
    @field:Schema(description = "예약 ID", example = "1")
    val id: Long,
    @field:Schema(description = "예약 상태", example = "PENDING")
    val status: ReservationStatus,
    @field:Schema(description = "예약 만료 시각", example = "2026-03-21T12:15:00")
    val expiresAt: LocalDateTime?,
    @field:Schema(description = "결제 정보")
    val payment: PaymentResponse,
    @field:Schema(description = "결제를 끝내지 않은 내 예약을 이어받았으면 true", example = "false")
    val resumed: Boolean = false,
    @field:Schema(description = "이어받는 사이 금액이 바뀌었으면 처음 금액, 아니면 null", example = "30000.00")
    val previousTotalPrice: BigDecimal? = null,
    @field:Schema(description = "쿠폰 적용 전 주문 금액", example = "30000.00")
    val orderAmount: BigDecimal? = null,
    @field:Schema(description = "쿠폰 할인액", example = "3000.00")
    val couponDiscount: BigDecimal = BigDecimal.ZERO,
    @field:Schema(description = "사용 예약한 발급 쿠폰 번호", example = "12")
    val userCouponId: Long? = null,
) {
    companion object {
        fun from(
            reservation: Reservation,
            payment: Payment,
        ): ReservationCreatedResponse =
            ReservationCreatedResponse(
                id = reservation.id,
                status = reservation.status,
                expiresAt = reservation.expiresAt,
                payment = PaymentResponse.from(payment),
                orderAmount = reservation.orderAmount,
                couponDiscount = reservation.couponDiscount,
                userCouponId = reservation.userCouponId,
            )
    }
}
