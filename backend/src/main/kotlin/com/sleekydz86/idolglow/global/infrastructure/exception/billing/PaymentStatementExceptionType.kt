package com.sleekydz86.idolglow.global.infrastructure.exception.billing

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class PaymentStatementExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    INVALID_SELECTION(
        "STATEMENT_INVALID_SELECTION",
        "거래명세서에 넣을 결제는 1건 이상 20건 이하로 골라야 합니다.",
        BAD_REQUEST,
    ),
    PAYMENT_NOT_FOUND(
        "STATEMENT_PAYMENT_NOT_FOUND",
        "결제를 찾을 수 없습니다.",
        NOT_FOUND,
    ),
    EMPTY(
        "STATEMENT_EMPTY",
        "거래명세서에 넣을 결제가 없습니다.",
        NOT_FOUND,
    ),
}

private const val BAD_REQUEST = 400
private const val NOT_FOUND = 404
