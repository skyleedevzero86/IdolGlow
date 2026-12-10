package com.sleekydz86.idolglow.global.infrastructure.exception.billing

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class AdminBillingExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    SUBSCRIPTION_NOT_FOUND(
        "ADMIN_BILLING_SUBSCRIPTION_NOT_FOUND",
        "Glow Pass 구독을 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    CHARGE_NOT_FOUND(
        "ADMIN_BILLING_CHARGE_NOT_FOUND",
        "이 구독의 결제 회차를 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    REASON_INVALID(
        "ADMIN_BILLING_REASON_INVALID",
        "관리자 사유는 1자 이상 200자 이하로 적어 주세요.",
        BAD_REQUEST,
    ),
    STATE_CONFLICT(
        "ADMIN_BILLING_STATE_CONFLICT",
        "지금 상태에서는 할 수 없는 작업입니다.",
        CONFLICT,
    ),
    TARGET_ACCOUNT_BLOCKED(
        "ADMIN_BILLING_TARGET_ACCOUNT_BLOCKED",
        "정지·거절·탈퇴 상태의 회원이라 할 수 없는 작업입니다. 회원 상태를 사용으로 바꾼 뒤 다시 시도해 주세요.",
        CONFLICT,
    ),
    NOT_CURRENT_SUBSCRIPTION(
        "ADMIN_BILLING_NOT_CURRENT_SUBSCRIPTION",
        "회원이 지금 이용 중인 구독이 아닙니다.",
        CONFLICT,
    ),
    METHOD_INVALID(
        "ADMIN_BILLING_METHOD_INVALID",
        "이 회원의 사용 가능한 카드가 아닙니다.",
        BAD_REQUEST,
    ),
    RECEIPT_NOT_FOUND(
        "ADMIN_BILLING_RECEIPT_NOT_FOUND",
        "이 회차의 영수증 주소가 없습니다.",
        NOT_FOUND,
    ),
}

private const val BAD_REQUEST = 400
private const val NOT_FOUND = 404
private const val CONFLICT = 409
