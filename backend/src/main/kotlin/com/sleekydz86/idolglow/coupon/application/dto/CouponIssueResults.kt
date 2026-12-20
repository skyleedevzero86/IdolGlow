package com.sleekydz86.idolglow.coupon.application.dto

data class CouponIssueSkip(
    val userId: Long,
    val reason: String,
)

data class CouponBulkIssueResult(
    val couponId: Long,
    val requested: Int,
    val issued: Int,
    val skipped: List<CouponIssueSkip>,
) {
    companion object {
        const val SKIP_USER_NOT_FOUND = "USER_NOT_FOUND"
        const val SKIP_ISSUE_LIMIT = "COUPON_ISSUE_LIMIT"
        const val SKIP_SOLD_OUT = "COUPON_SOLD_OUT"
    }
}
