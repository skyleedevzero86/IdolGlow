package com.sleekydz86.idolglow.coupon.domain

enum class CouponDiscountType { FIXED_AMOUNT, PERCENT }

enum class CouponProductScope { ALL, SELECTED }

enum class CouponIssueMode { CLAIM, ADMIN }

enum class CouponStatus {
    DRAFT,
    ACTIVE,
    PAUSED,
    ENDED,
    ;

    fun canMoveTo(next: CouponStatus): Boolean =
        when (this) {
            DRAFT -> next == ACTIVE || next == ENDED
            ACTIVE -> next == PAUSED || next == ENDED
            PAUSED -> next == ACTIVE || next == ENDED
            ENDED -> false
        }
}

enum class UserCouponStatus { AVAILABLE, RESERVED, USED, EXPIRED, REVOKED }

enum class CouponHistoryEvent { ISSUED, RESERVED, USED, RELEASED, RESTORED, EXPIRED, REVOKED, RECONCILED }
