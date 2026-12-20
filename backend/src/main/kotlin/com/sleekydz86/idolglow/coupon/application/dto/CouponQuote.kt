package com.sleekydz86.idolglow.coupon.application.dto

import com.sleekydz86.idolglow.coupon.domain.CouponDiscountType

data class CouponSnapshot(
    val couponId: Long,
    val userCouponId: Long,
    val name: String,
    val discountType: CouponDiscountType,
    val discountValue: Long,
    val maxDiscountAmount: Long?,
    val minOrderAmount: Long?,
    val orderAmount: Long,
    val discount: Long,
)

data class CouponQuote(
    val userCouponId: Long,
    val orderAmount: Long,
    val discount: Long,
    val payAmount: Long,
    val snapshot: CouponSnapshot,
    val snapshotJson: String,
)

data class CouponPreviewItem(
    val userCouponId: Long,
    val coupon: CouponResponse,
    val expiresAt: java.time.LocalDateTime,
    val usable: Boolean,
    val reason: String?,
    val discount: Long,
    val payAmount: Long,
)

data class CouponPreviewResponse(
    val orderAmount: Long,
    val items: List<CouponPreviewItem>,
)
