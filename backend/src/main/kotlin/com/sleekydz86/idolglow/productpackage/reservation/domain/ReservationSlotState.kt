package com.sleekydz86.idolglow.productpackage.reservation.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.reservation.ReservationExceptionType
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

data class ReservationSlotState(
    val productId: Long,
    val isBooked: Boolean,
    val holdReservationId: Long?,
    val holdExpiresAt: LocalDateTime?,
    val reservationDate: LocalDate,
    val startTime: LocalTime,
    val capacity: Int = 1,
) {
    fun validateBookable(
        productId: Long,
        now: LocalDateTime,
    ) {
        if (hasStarted(now)) throw CustomException(ReservationExceptionType.SLOT_ALREADY_STARTED)
        validateAvailability(productId, now)
    }

    fun validateAvailability(
        productId: Long,
        now: LocalDateTime,
    ) {
        if (isBooked) throw CustomException(ReservationExceptionType.SLOT_ALREADY_BOOKED)
        require(this.productId == productId) { "해당 슬롯은 상품 ID $productId 에 속하지 않습니다." }
        if (isHeld(now)) throw CustomException(ReservationExceptionType.SLOT_HELD)
    }

    fun isOccupied(now: LocalDateTime): Boolean = isBooked || isHeld(now)

    private fun hasStarted(now: LocalDateTime): Boolean = !LocalDateTime.of(reservationDate, startTime).isAfter(now)

    private fun isHeld(now: LocalDateTime): Boolean = holdReservationId != null && holdExpiresAt?.isAfter(now) == true
}
