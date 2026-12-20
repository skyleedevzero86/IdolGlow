package com.sleekydz86.idolglow.coupon.adapter.graphql

import com.sleekydz86.idolglow.coupon.domain.CouponDiscountType
import com.sleekydz86.idolglow.coupon.domain.CouponDraft
import com.sleekydz86.idolglow.coupon.domain.CouponIssueMode
import com.sleekydz86.idolglow.coupon.domain.CouponPolicy
import com.sleekydz86.idolglow.coupon.domain.CouponProductScope
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import java.time.LocalDateTime
import java.time.format.DateTimeParseException

data class CouponGraphQlInput(
    val name: String,
    val guideText: String?,
    val discountType: String,
    val discountValue: Int,
    val maxDiscountAmount: Int?,
    val minOrderAmount: Int?,
    val productScope: String,
    val productIds: List<String>?,
    val issueMode: String,
    val issueStartsAt: String,
    val issueEndsAt: String,
    val validUntil: String?,
    val validDays: Int?,
    val perUserLimit: Int,
    val totalLimit: Int?,
) {
    fun toDraft(): CouponDraft =
        CouponDraft(
            name = name,
            guideText = guideText.orEmpty(),
            policy =
                CouponPolicy(
                    enumOf<CouponDiscountType>(discountType),
                    discountValue.toLong(),
                    maxDiscountAmount?.toLong(),
                    minOrderAmount?.toLong(),
                ),
            productScope = enumOf<CouponProductScope>(productScope),
            productIds = productIds.orEmpty().map(::idOf).toSet(),
            issueMode = enumOf<CouponIssueMode>(issueMode),
            issueStartsAt = timeOf(issueStartsAt),
            issueEndsAt = timeOf(issueEndsAt),
            validUntil = validUntil?.let(::timeOf),
            validDays = validDays,
            perUserLimit = perUserLimit,
            totalLimit = totalLimit,
        )
}

fun couponStatusOf(value: String): CouponStatus = enumOf(value)

fun idOf(value: String): Long =
    value.toLongOrNull()?.takeIf { it > 0 } ?: throw CustomException(CouponExceptionType.INVALID)

private inline fun <reified T : Enum<T>> enumOf(value: String): T =
    enumValues<T>().firstOrNull { it.name == value } ?: throw CustomException(CouponExceptionType.INVALID)

private fun timeOf(value: String): LocalDateTime =
    try {
        LocalDateTime.parse(value)
    } catch (error: DateTimeParseException) {
        throw CustomException(CouponExceptionType.INVALID, cause = error)
    }
