package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.AdminBillingExceptionType

object AdminBillingReason {
    const val MAX_CODE_POINTS = 200

    fun normalize(raw: String?): String {
        val trimmed = raw?.trim().orEmpty()
        val length = trimmed.codePointCount(0, trimmed.length)
        if (length !in 1..MAX_CODE_POINTS) {
            throw CustomException(AdminBillingExceptionType.REASON_INVALID)
        }
        return trimmed
    }
}
