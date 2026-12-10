package com.sleekydz86.idolglow.global.infrastructure.exception.review

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class ProductReviewExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    ALREADY_WRITTEN("PRODUCT_REVIEW_ALREADY_WRITTEN", "이 상품에는 이미 리뷰를 작성했습니다.", BAD_REQUEST_STATUS),
    RESERVATION_ALREADY_USED("PRODUCT_REVIEW_RESERVATION_ALREADY_USED", "이 예약으로 이미 리뷰가 등록되었습니다.", BAD_REQUEST_STATUS),
    RESERVATION_MISMATCH("PRODUCT_REVIEW_RESERVATION_MISMATCH", "예약이 해당 상품과 일치하지 않습니다.", BAD_REQUEST_STATUS),
    RESERVATION_NOT_BOOKED("PRODUCT_REVIEW_RESERVATION_NOT_BOOKED", "확정된 예약만 리뷰를 작성할 수 있습니다.", BAD_REQUEST_STATUS),
    BEFORE_VISIT("PRODUCT_REVIEW_BEFORE_VISIT", "방문일 이후에만 리뷰를 작성할 수 있습니다.", BAD_REQUEST_STATUS),
}

private const val BAD_REQUEST_STATUS = 400
