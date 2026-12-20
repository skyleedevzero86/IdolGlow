package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.CollectionTable
import jakarta.persistence.Column
import jakarta.persistence.ElementCollection
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.ForeignKey
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.Table
import java.time.LocalDateTime

@Entity
@Table(name = "coupons")
class Coupon(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(nullable = false, length = 60)
    var name: String,
    @Column(name = "guide_text", nullable = false, length = 500)
    var guideText: String,
    @Enumerated(EnumType.STRING)
    @Column(name = "discount_type", nullable = false, length = 20)
    var discountType: CouponDiscountType,
    @Column(name = "discount_value", nullable = false)
    var discountValue: Long,
    @Column(name = "max_discount_amount")
    var maxDiscountAmount: Long?,
    @Column(name = "min_order_amount")
    var minOrderAmount: Long?,
    @Enumerated(EnumType.STRING)
    @Column(name = "product_scope", nullable = false, length = 20)
    var productScope: CouponProductScope,
    @Enumerated(EnumType.STRING)
    @Column(name = "issue_mode", nullable = false, length = 20)
    var issueMode: CouponIssueMode,
    @Column(name = "issue_starts_at", nullable = false)
    var issueStartsAt: LocalDateTime,
    @Column(name = "issue_ends_at", nullable = false)
    var issueEndsAt: LocalDateTime,
    @Column(name = "valid_until")
    var validUntil: LocalDateTime?,
    @Column(name = "valid_days")
    var validDays: Int?,
    @Column(name = "per_user_limit", nullable = false)
    var perUserLimit: Int,
    @Column(name = "total_limit")
    var totalLimit: Int?,
) : BaseEntity() {
    @ElementCollection(fetch = FetchType.LAZY)
    @CollectionTable(
        name = "coupon_products",
        joinColumns = [JoinColumn(name = "coupon_id")],
        foreignKey = ForeignKey(name = "fk_coupon_products_coupon"),
    )
    @Column(name = "product_id", nullable = false)
    var productIds: MutableSet<Long> = mutableSetOf()
        protected set

    @Column(name = "issued_count", nullable = false)
    var issuedCount: Int = 0
        protected set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: CouponStatus = CouponStatus.DRAFT
        protected set

    val policy: CouponPolicy
        get() = CouponPolicy(discountType, discountValue, maxDiscountAmount, minOrderAmount)

    fun changeStatus(next: CouponStatus) {
        if (!status.canMoveTo(next)) throw CustomException(CouponExceptionType.STATE_INVALID)
        status = next
    }

    fun update(draft: CouponDraft) {
        if (issuedCount > 0) requireUnlockedChange(draft)
        apply(draft)
    }

    fun issue(
        now: LocalDateTime,
        byAdmin: Boolean,
    ) {
        if (!issuableBy(byAdmin, now)) throw CustomException(CouponExceptionType.NOT_ISSUABLE)
        if (totalLimit?.let { issuedCount >= it } == true) throw CustomException(CouponExceptionType.SOLD_OUT)
        issuedCount += 1
    }

    fun issuableBy(
        byAdmin: Boolean,
        now: LocalDateTime,
    ): Boolean =
        expiresAtFor(now).isAfter(now) &&
            if (byAdmin) {
                status == CouponStatus.ACTIVE || status == CouponStatus.PAUSED
            } else {
                issueMode == CouponIssueMode.CLAIM && status == CouponStatus.ACTIVE && inIssueWindow(now)
            }

    fun inIssueWindow(now: LocalDateTime): Boolean = !now.isBefore(issueStartsAt) && now.isBefore(issueEndsAt)

    fun expiresAtFor(issuedAt: LocalDateTime): LocalDateTime =
        validUntil ?: issuedAt.plusDays(requireNotNull(validDays).toLong())

    fun appliesTo(productId: Long): Boolean = productScope == CouponProductScope.ALL || productId in productIds

    private fun requireUnlockedChange(draft: CouponDraft) {
        val sameRules =
            draft.policy == policy &&
                draft.productScope == productScope &&
                draft.productIds == productIds.toSet() &&
                draft.validUntil == validUntil &&
                draft.validDays == validDays &&
                draft.issueMode == issueMode &&
                draft.issueStartsAt == issueStartsAt &&
                draft.perUserLimit == perUserLimit
        val limitKept = draft.totalLimit == totalLimit || (totalLimit != null && (draft.totalLimit ?: 0) > totalLimit!!)
        if (!sameRules || !limitKept) throw CustomException(CouponExceptionType.POLICY_LOCKED)
    }

    private fun apply(draft: CouponDraft) {
        name = draft.name
        guideText = draft.guideText
        discountType = draft.policy.discountType
        discountValue = draft.policy.discountValue
        maxDiscountAmount = draft.policy.maxDiscountAmount
        minOrderAmount = draft.policy.minOrderAmount
        productScope = draft.productScope
        productIds = draft.productIds.toMutableSet()
        issueMode = draft.issueMode
        issueStartsAt = draft.issueStartsAt
        issueEndsAt = draft.issueEndsAt
        validUntil = draft.validUntil
        validDays = draft.validDays
        perUserLimit = draft.perUserLimit
        totalLimit = draft.totalLimit
    }

    companion object {
        fun create(draft: CouponDraft): Coupon =
            Coupon(
                name = draft.name,
                guideText = draft.guideText,
                discountType = draft.policy.discountType,
                discountValue = draft.policy.discountValue,
                maxDiscountAmount = draft.policy.maxDiscountAmount,
                minOrderAmount = draft.policy.minOrderAmount,
                productScope = draft.productScope,
                issueMode = draft.issueMode,
                issueStartsAt = draft.issueStartsAt,
                issueEndsAt = draft.issueEndsAt,
                validUntil = draft.validUntil,
                validDays = draft.validDays,
                perUserLimit = draft.perUserLimit,
                totalLimit = draft.totalLimit,
            ).also { it.productIds = draft.productIds.toMutableSet() }
    }
}
