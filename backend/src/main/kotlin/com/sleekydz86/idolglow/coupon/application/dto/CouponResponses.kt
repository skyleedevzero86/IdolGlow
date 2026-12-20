package com.sleekydz86.idolglow.coupon.application.dto

import com.sleekydz86.idolglow.coupon.domain.Coupon
import com.sleekydz86.idolglow.coupon.domain.CouponDiscountType
import com.sleekydz86.idolglow.coupon.domain.CouponIssueMode
import com.sleekydz86.idolglow.coupon.domain.CouponProductScope
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.domain.UserCouponStatus
import java.time.LocalDateTime

data class CouponResponse(
    val id: Long,
    val name: String,
    val guideText: String,
    val discountType: CouponDiscountType,
    val discountValue: Long,
    val maxDiscountAmount: Long?,
    val minOrderAmount: Long?,
    val productScope: CouponProductScope,
    val productIds: List<Long>,
    val issueMode: CouponIssueMode,
    val issueStartsAt: LocalDateTime,
    val issueEndsAt: LocalDateTime,
    val validUntil: LocalDateTime?,
    val validDays: Int?,
    val perUserLimit: Int,
    val totalLimit: Int?,
    val issuedCount: Int,
    val status: CouponStatus,
) {
    companion object {
        fun from(coupon: Coupon): CouponResponse =
            CouponResponse(
                id = coupon.id,
                name = coupon.name,
                guideText = coupon.guideText,
                discountType = coupon.discountType,
                discountValue = coupon.discountValue,
                maxDiscountAmount = coupon.maxDiscountAmount,
                minOrderAmount = coupon.minOrderAmount,
                productScope = coupon.productScope,
                productIds = coupon.productIds.sorted(),
                issueMode = coupon.issueMode,
                issueStartsAt = coupon.issueStartsAt,
                issueEndsAt = coupon.issueEndsAt,
                validUntil = coupon.validUntil,
                validDays = coupon.validDays,
                perUserLimit = coupon.perUserLimit,
                totalLimit = coupon.totalLimit,
                issuedCount = coupon.issuedCount,
                status = coupon.status,
            )
    }
}

data class CouponPageResponse(
    val items: List<CouponResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)

data class CouponUsageResponse(
    val coupon: CouponResponse,
    val countsByStatus: Map<UserCouponStatus, Long>,
)

data class UserCouponResponse(
    val id: Long,
    val couponId: Long,
    val userId: Long,
    val status: UserCouponStatus,
    val expiresAt: LocalDateTime,
    val reservationId: Long?,
    val usedAt: LocalDateTime?,
    val issuedAt: LocalDateTime?,
    val coupon: CouponResponse,
) {
    companion object {
        fun from(
            userCoupon: UserCoupon,
            now: LocalDateTime,
        ): UserCouponResponse =
            UserCouponResponse(
                id = userCoupon.id,
                couponId = userCoupon.coupon.id,
                userId = userCoupon.userId,
                status = userCoupon.displayStatus(now),
                expiresAt = userCoupon.expiresAt,
                reservationId = userCoupon.reservationId,
                usedAt = userCoupon.usedAt,
                issuedAt = userCoupon.createdAt,
                coupon = CouponResponse.from(userCoupon.coupon),
            )
    }
}

data class UserCouponPageResponse(
    val items: List<UserCouponResponse>,
    val page: Int,
    val size: Int,
    val totalElements: Long,
    val totalPages: Int,
)

data class ClaimableCouponResponse(
    val coupon: CouponResponse,
    val claimedCount: Int,
    val soldOut: Boolean,
)
