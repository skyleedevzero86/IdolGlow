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
}

private const val CONFLICT = 409
