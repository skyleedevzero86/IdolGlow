package com.sleekydz86.idolglow.global.infrastructure.exception.reservation

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ReservationExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    SLOT_ALREADY_BOOKED("RESERVATION_SLOT_ALREADY_BOOKED", "이미 예약된 슬롯입니다.", CONFLICT),
    SLOT_HELD("RESERVATION_SLOT_HELD", "다른 예약이 이미 선점한 슬롯입니다.", CONFLICT),
    SLOT_ALREADY_STARTED("SLOT_ALREADY_STARTED", "이미 시작 시각이 지난 체험 시간입니다.", CONFLICT),
    FREE_CANCEL_EXPIRED("RESERVATION_FREE_CANCEL_EXPIRED", "무료 취소 기한이 지나 취소할 수 없습니다.", CONFLICT),
}

private const val CONFLICT = 409
