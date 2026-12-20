package com.sleekydz86.idolglow.global.infrastructure.exception.coupon

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class CouponExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    NOT_FOUND("COUPON_NOT_FOUND", "쿠폰을 찾을 수 없습니다.", NOT_FOUND_STATUS),
    NOT_ISSUABLE("COUPON_NOT_ISSUABLE", "지금은 받을 수 없는 쿠폰입니다.", CONFLICT_STATUS),
    ISSUE_LIMIT("COUPON_ISSUE_LIMIT", "이 쿠폰은 더 받을 수 없습니다.", CONFLICT_STATUS),
    SOLD_OUT("COUPON_SOLD_OUT", "쿠폰이 모두 소진되었습니다.", CONFLICT_STATUS),
    NOT_OWNED("COUPON_NOT_OWNED", "본인 쿠폰만 쓸 수 있습니다.", FORBIDDEN_STATUS),
    EXPIRED("COUPON_EXPIRED", "사용 기한이 지난 쿠폰입니다.", CONFLICT_STATUS),
    ENDED("COUPON_ENDED", "종료된 쿠폰입니다.", CONFLICT_STATUS),
    IN_USE("COUPON_IN_USE", "이미 다른 예약에 쓰고 있거나 사용한 쿠폰입니다.", CONFLICT_STATUS),
    NOT_APPLICABLE("COUPON_NOT_APPLICABLE", "이 상품에는 쓸 수 없는 쿠폰입니다.", BAD_REQUEST_STATUS),
    MIN_ORDER("COUPON_MIN_ORDER", "최소 주문 금액보다 적어 쓸 수 없는 쿠폰입니다.", BAD_REQUEST_STATUS),
    AMOUNT_TOO_LOW("COUPON_AMOUNT_TOO_LOW", "할인 뒤 결제 금액이 최소 결제 금액보다 적어 쓸 수 없습니다.", BAD_REQUEST_STATUS),
    STATE_INVALID("COUPON_STATE_INVALID", "지금 쿠폰 상태에서는 할 수 없는 처리입니다.", CONFLICT_STATUS),
    NOT_REVOCABLE("COUPON_NOT_REVOCABLE", "사용 중이거나 사용한 쿠폰은 회수할 수 없습니다.", CONFLICT_STATUS),
    POLICY_LOCKED("COUPON_POLICY_LOCKED", "발급된 쿠폰의 할인 조건은 바꿀 수 없습니다.", CONFLICT_STATUS),
    INVALID("COUPON_INVALID", "쿠폰 정보가 올바르지 않습니다.", BAD_REQUEST_STATUS),
}

private const val BAD_REQUEST_STATUS = 400
private const val FORBIDDEN_STATUS = 403
private const val NOT_FOUND_STATUS = 404
private const val CONFLICT_STATUS = 409
