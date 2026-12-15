package com.sleekydz86.idolglow.global.infrastructure.exception.billing

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomExceptionType

enum class BillingChargeCancelExceptionType(
    override val errorCode: String,
    override val message: String,
    override val httpStatusCode: Int,
) : CustomExceptionType {
    NOT_FOUND("BILLING_CHARGE_NOT_FOUND", "결제 회차를 찾을 수 없습니다.", NOT_FOUND_STATUS),
    CANCELING("BILLING_CHARGE_CANCELING", "취소를 처리하고 있는 회차입니다. 잠시 뒤 다시 확인해 주세요.", CONFLICT),
    ALREADY_CANCELED("BILLING_CHARGE_ALREADY_CANCELED", "이미 취소된 회차입니다.", CONFLICT),
    NOT_CANCELABLE("BILLING_CHARGE_NOT_CANCELABLE", "결제 완료된 회차만 취소할 수 있습니다.", CONFLICT),
    CANCEL_EXPIRED("BILLING_CHARGE_CANCEL_EXPIRED", "결제일로부터 14일이 지나 취소할 수 없습니다.", CONFLICT),
    CANCEL_REJECTED("BILLING_CHARGE_CANCEL_REJECTED", "결제 취소에 실패했습니다. 잠시 뒤 다시 시도해 주세요.", CONFLICT),
    CANCEL_PENDING("BILLING_CHARGE_CANCEL_PENDING", "결제 취소 결과를 확인하고 있습니다. 잠시 뒤 다시 확인해 주세요.", CONFLICT),
    REFUND_REVIEW_REQUIRED(
        "BILLING_REFUND_REVIEW_REQUIRED",
        "적립금과 연결된 결제라 자동으로 환불할 수 없습니다. 고객센터에서 정산을 확인한 뒤 처리해 드립니다.",
        CONFLICT,
    ),
    CHARGE_IN_PROGRESS("BILLING_CHARGE_IN_PROGRESS", "처리 중인 결제가 있어 지금은 환불할 수 없습니다. 잠시 뒤 다시 시도해 주세요.", CONFLICT),
}

private const val NOT_FOUND_STATUS = 404
private const val CONFLICT = 409
