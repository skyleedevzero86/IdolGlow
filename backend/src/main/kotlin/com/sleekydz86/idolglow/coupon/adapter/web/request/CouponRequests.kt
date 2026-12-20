package com.sleekydz86.idolglow.coupon.adapter.web.request

import com.sleekydz86.idolglow.coupon.domain.CouponDiscountType
import com.sleekydz86.idolglow.coupon.domain.CouponDraft
import com.sleekydz86.idolglow.coupon.domain.CouponIssueMode
import com.sleekydz86.idolglow.coupon.domain.CouponPolicy
import com.sleekydz86.idolglow.coupon.domain.CouponProductScope
import com.sleekydz86.idolglow.coupon.domain.CouponStatus
import io.swagger.v3.oas.annotations.media.Schema
import java.time.LocalDateTime

@Schema(description = "쿠폰 정의 저장 요청")
data class CouponSaveRequest(
    @field:Schema(description = "이름, 1~60자", example = "첫 예약 3천원 할인")
    val name: String,
    @field:Schema(description = "안내 문구, 0~500자")
    val guideText: String? = null,
    @field:Schema(description = "할인 방식", example = "FIXED_AMOUNT")
    val discountType: CouponDiscountType,
    @field:Schema(description = "정액은 원, 정률은 퍼센트", example = "3000")
    val discountValue: Long,
    @field:Schema(description = "정률 최대 할인액")
    val maxDiscountAmount: Long? = null,
    @field:Schema(description = "최소 주문 금액")
    val minOrderAmount: Long? = null,
    @field:Schema(description = "적용 상품 범위", example = "ALL")
    val productScope: CouponProductScope,
    @field:Schema(description = "지정 상품 번호 목록")
    val productIds: List<Long>? = null,
    @field:Schema(description = "발급 방식", example = "CLAIM")
    val issueMode: CouponIssueMode,
    val issueStartsAt: LocalDateTime,
    val issueEndsAt: LocalDateTime,
    @field:Schema(description = "고정 종료 시각. validDays 와 둘 중 하나")
    val validUntil: LocalDateTime? = null,
    @field:Schema(description = "발급 뒤 N일, 1~365")
    val validDays: Int? = null,
    val perUserLimit: Int,
    val totalLimit: Int? = null,
) {
    fun toDraft(): CouponDraft =
        CouponDraft(
            name = name,
            guideText = guideText.orEmpty(),
            policy = CouponPolicy(discountType, discountValue, maxDiscountAmount, minOrderAmount),
            productScope = productScope,
            productIds = productIds.orEmpty().toSet(),
            issueMode = issueMode,
            issueStartsAt = issueStartsAt,
            issueEndsAt = issueEndsAt,
            validUntil = validUntil,
            validDays = validDays,
            perUserLimit = perUserLimit,
            totalLimit = totalLimit,
        )
}

@Schema(description = "쿠폰 상태 변경 요청")
data class CouponStatusRequest(
    val status: CouponStatus,
)

@Schema(description = "관리자 지정 발급 요청")
data class CouponBulkIssueRequest(
    @field:Schema(description = "회원 번호 목록, 1~500명")
    val userIds: List<Long>,
)

@Schema(description = "발급 쿠폰 회수 요청")
data class CouponRevokeRequest(
    val reason: String? = null,
)
