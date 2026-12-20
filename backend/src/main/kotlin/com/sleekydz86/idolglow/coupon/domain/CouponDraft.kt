package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import java.time.LocalDateTime

data class CouponDraft(
    val name: String,
    val guideText: String,
    val policy: CouponPolicy,
    val productScope: CouponProductScope,
    val productIds: Set<Long>,
    val issueMode: CouponIssueMode,
    val issueStartsAt: LocalDateTime,
    val issueEndsAt: LocalDateTime,
    val validUntil: LocalDateTime?,
    val validDays: Int?,
    val perUserLimit: Int,
    val totalLimit: Int?,
) {
    fun normalized(): CouponDraft {
        val trimmedName = CouponText.trim(name)
        val trimmedGuide = CouponText.trim(guideText)
        val valid =
            CouponText.length(trimmedName) in NAME_RANGE &&
                CouponText.length(trimmedGuide) <= GUIDE_MAX &&
                productsValid() &&
                issueEndsAt.isAfter(issueStartsAt) &&
                validityValid() &&
                perUserLimit in PER_USER_RANGE &&
                (totalLimit == null || totalLimit in TOTAL_RANGE)
        if (!valid) throw CustomException(CouponExceptionType.INVALID)
        policy.validate()
        return copy(name = trimmedName, guideText = trimmedGuide)
    }

    private fun productsValid(): Boolean =
        when (productScope) {
            CouponProductScope.ALL -> productIds.isEmpty()
            CouponProductScope.SELECTED -> productIds.size in PRODUCT_RANGE && productIds.all { it > 0 }
        }

    private fun validityValid(): Boolean =
        (validUntil == null) != (validDays == null) &&
            (validDays == null || validDays in DAYS_RANGE) &&
            (validUntil == null || validUntil.isAfter(issueStartsAt))

    companion object {
        val NAME_RANGE = 1..60
        const val GUIDE_MAX = 500
        val PRODUCT_RANGE = 1..100
        val DAYS_RANGE = 1..365
        val PER_USER_RANGE = 1..10
        val TOTAL_RANGE = 1..1_000_000
    }
}

object CouponText {
    fun trim(value: String): String = value.trim { it.isWhitespace() || it == '\u00A0' }

    fun length(value: String): Int = value.codePointCount(0, value.length)
}
