package com.sleekydz86.idolglow.global.infrastructure.exception.reservation

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class CapacityExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    EXCEEDED("CAPACITY_EXCEEDED", "남은 인원·개수가 모자랍니다.", CONFLICT),
    MEMBER_LIMIT("CAPACITY_MEMBER_LIMIT", "한 사람이 살 수 있는 수를 넘었습니다.", CONFLICT),
    QUANTITY_INVALID("CAPACITY_QUANTITY_INVALID", "인원·개수는 1 이상 한 사람 최대 수 이하로 골라 주세요.", BAD_REQUEST),
    BELOW_SOLD("CAPACITY_BELOW_SOLD", "이미 팔린 수보다 작게 줄일 수 없습니다.", CONFLICT),
    PRODUCT_KIND_LOCKED("PRODUCT_KIND_LOCKED", "예약이 있는 상품은 종류를 바꿀 수 없습니다.", CONFLICT),
}

private const val BAD_REQUEST = 400
private const val CONFLICT = 409
