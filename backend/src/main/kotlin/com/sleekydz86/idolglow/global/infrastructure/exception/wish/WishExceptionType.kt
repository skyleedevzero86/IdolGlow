package com.sleekydz86.idolglow.global.infrastructure.exception.wish

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class WishExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    PRODUCT_ENDED("WISH_PRODUCT_ENDED", "판매가 끝난 상품은 찜할 수 없습니다.", CONFLICT),
    SLOT_ENDED("WISH_SLOT_ENDED", "예약이 끝난 시간은 찜할 수 없습니다.", CONFLICT),
    CONFLICT_REQUEST("WISH_CONFLICT", "찜을 처리하고 있습니다. 잠시 뒤 다시 시도해 주세요.", CONFLICT),
    TARGET_ENDED("WISH_TARGET_ENDED", "종료가 된 상품입니다.", CONFLICT),
    TITLE_INVALID("WISH_TITLE_INVALID", "공연 제목이 비어 있거나 너무 깁니다.", BAD_REQUEST),
    STATUS_TOO_MANY("WISH_STATUS_TOO_MANY", "찜 상태는 종류마다 50개까지 한 번에 확인할 수 있습니다.", BAD_REQUEST),
}

private const val CONFLICT = 409
private const val BAD_REQUEST = 400
