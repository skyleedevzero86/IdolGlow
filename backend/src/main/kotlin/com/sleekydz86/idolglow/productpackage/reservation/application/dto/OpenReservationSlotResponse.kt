package com.sleekydz86.idolglow.productpackage.reservation.application.dto

import io.swagger.v3.oas.annotations.media.Schema
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

@Schema(description = "회원이 고를 수 있는 예약 슬롯")
data class OpenReservationSlotResponse(
    val reservationSlotId: Long,
    val reservationDate: LocalDate,
    val startTime: LocalTime,
    val endTime: LocalTime,
    @field:Schema(description = "지금 예약할 수 있는지. 예약됐거나 다른 회원이 결제 중이면 false. 내가 잡아 둔 칸은 true")
    val available: Boolean,
    @field:Schema(description = "로그인한 회원이 결제를 끝내지 않고 잡아 둔 칸이면 true")
    val heldByMe: Boolean = false,
    @field:Schema(description = "Glow Pass 회원 오픈 시각")
    val memberOpenAt: LocalDateTime,
    @field:Schema(description = "일반 오픈 시각")
    val publicOpenAt: LocalDateTime,
    @field:Schema(description = "로그인한 회원이 낼 금액 원 단위")
    val totalPrice: BigDecimal,
    @field:Schema(description = "Glow Pass 이용권이 있을 때 내는 금액 원 단위. 이용권 회원이면 totalPrice 와 같다")
    val memberPrice: BigDecimal,
    @field:Schema(description = "totalPrice 에 이용권 회원가가 적용됐으면 true")
    val membershipApplied: Boolean,
)
