package com.sleekydz86.idolglow.global.infrastructure.exception.billing

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class BillingReceiptExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    CHARGE_NOT_FOUND(
        "BILLING_CHARGE_NOT_FOUND",
        "결제 회차를 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    RECEIPT_NOT_FOUND(
        "BILLING_RECEIPT_NOT_FOUND",
        "영수증을 찾을 수 없습니다.",
        NOT_FOUND,
    ),
}

private const val NOT_FOUND = 404
