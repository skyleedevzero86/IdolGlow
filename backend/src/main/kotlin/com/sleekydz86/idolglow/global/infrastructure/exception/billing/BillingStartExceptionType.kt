package com.sleekydz86.idolglow.global.infrastructure.exception.billing

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class BillingStartExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    ALREADY_ACTIVE("BILLING_ALREADY_ACTIVE", "이미 이용 중인 Glow Pass 가 있습니다. 기간 변경은 이용권 변경에서 해 주세요.", CONFLICT),
    START_IN_PROGRESS("BILLING_START_IN_PROGRESS", "처리 중인 Glow Pass 결제가 있습니다. 잠시 뒤 결과를 확인해 주세요.", CONFLICT),
}

private const val CONFLICT = 409
