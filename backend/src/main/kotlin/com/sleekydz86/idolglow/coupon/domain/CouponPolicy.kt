package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType

data class CouponPolicy(
    val discountType: CouponDiscountType,
    val discountValue: Long,
    val maxDiscountAmount: Long?,
    val minOrderAmount: Long?,
) {
    fun validate() {
        val valueRange = if (discountType == CouponDiscountType.PERCENT) PERCENT_RANGE else FIXED_RANGE
        val valid =
            discountValue in valueRange &&
                (maxDiscountAmount == null || maxDiscountAmount in AMOUNT_RANGE) &&
                (minOrderAmount == null || minOrderAmount in AMOUNT_RANGE) &&
                (maxDiscountAmount == null || discountType == CouponDiscountType.PERCENT)
        if (!valid) throw CustomException(CouponExceptionType.INVALID)
    }

    fun discountFor(orderAmount: Long): Long {
        if (orderAmount <= 0) return 0
        val raw =
            when (discountType) {
                CouponDiscountType.FIXED_AMOUNT -> discountValue
                CouponDiscountType.PERCENT -> Math.multiplyExact(orderAmount, discountValue) / PERCENT_BASE
            }
        val capped = maxDiscountAmount?.let { minOf(raw, it) } ?: raw
        return minOf(capped, orderAmount)
    }

    fun meetsMinimum(orderAmount: Long): Boolean = minOrderAmount == null || orderAmount >= minOrderAmount

    companion object {
        const val PERCENT_BASE = 100L
        val FIXED_RANGE = 1L..1_000_000L
        val PERCENT_RANGE = 1L..90L
        val AMOUNT_RANGE = 1L..10_000_000L
    }
}
