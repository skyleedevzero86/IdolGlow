package com.sleekydz86.idolglow.coupon.domain

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.coupon.CouponExceptionType
import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.FetchType
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.JoinColumn
import jakarta.persistence.ManyToOne
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import jakarta.persistence.Version
import java.time.LocalDateTime

@Entity
@Table(
    name = "user_coupons",
    uniqueConstraints = [
        UniqueConstraint(name = "uk_user_coupons_issue_seq", columnNames = ["coupon_id", "user_id", "issue_seq"]),
        UniqueConstraint(name = "uk_user_coupons_reservation", columnNames = ["reservation_id"]),
    ],
)
class UserCoupon(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "coupon_id", nullable = false)
    val coupon: Coupon,
    @Column(name = "user_id", nullable = false)
    val userId: Long,
    @Column(name = "issue_seq", nullable = false)
    val issueSeq: Int,
    @Column(name = "expires_at", nullable = false)
    val expiresAt: LocalDateTime,
) : BaseEntity() {
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    var status: UserCouponStatus = UserCouponStatus.AVAILABLE
        protected set

    @Column(name = "reservation_id")
    var reservationId: Long? = null
        protected set

    @Column(name = "payment_id")
    var paymentId: Long? = null
        protected set

    @Column(name = "used_at")
    var usedAt: LocalDateTime? = null
        protected set

    @Version
    @Column(nullable = false)
    var version: Long = 0L
        protected set

    fun assertUsableBy(
        userId: Long,
        productId: Long,
        now: LocalDateTime,
    ) {
        val reason =
            when {
                this.userId != userId -> CouponExceptionType.NOT_OWNED
                status != UserCouponStatus.AVAILABLE -> stateError()
                coupon.status == CouponStatus.ENDED -> CouponExceptionType.ENDED
                !now.isBefore(expiresAt) -> CouponExceptionType.EXPIRED
                !coupon.appliesTo(productId) -> CouponExceptionType.NOT_APPLICABLE
                else -> null
            }
        reason?.let { throw CustomException(it) }
    }

    fun reserve(
        reservationId: Long,
        paymentId: Long,
    ): UserCouponStatus {
        if (status != UserCouponStatus.AVAILABLE) throw CustomException(stateError())
        return move(UserCouponStatus.RESERVED).also {
            this.reservationId = reservationId
            this.paymentId = paymentId
        }
    }

    fun markUsed(
        paymentId: Long,
        now: LocalDateTime,
    ): Boolean {
        if (status == UserCouponStatus.USED && this.paymentId == paymentId) return false
        if (status != UserCouponStatus.RESERVED || this.paymentId != paymentId) {
            throw CustomException(CouponExceptionType.STATE_INVALID)
        }
        move(UserCouponStatus.USED)
        usedAt = now
        return true
    }

    fun release(
        paymentId: Long,
        now: LocalDateTime,
    ): Boolean {
        if (status != UserCouponStatus.RESERVED || this.paymentId != paymentId) return false
        moveBack(now)
        return true
    }

    fun restoreAfterRefund(
        paymentId: Long,
        now: LocalDateTime,
    ): Boolean {
        if (status != UserCouponStatus.USED || this.paymentId != paymentId) return false
        moveBack(now)
        usedAt = null
        return true
    }

    fun expire(now: LocalDateTime): Boolean {
        val due = !now.isBefore(expiresAt) || coupon.status == CouponStatus.ENDED
        if (status != UserCouponStatus.AVAILABLE || !due) return false
        move(UserCouponStatus.EXPIRED)
        return true
    }

    fun revoke() {
        when (status) {
            UserCouponStatus.AVAILABLE -> move(UserCouponStatus.REVOKED)
            UserCouponStatus.RESERVED, UserCouponStatus.USED ->
                throw CustomException(CouponExceptionType.NOT_REVOCABLE)
            else -> throw CustomException(CouponExceptionType.STATE_INVALID)
        }
    }

    fun displayStatus(now: LocalDateTime): UserCouponStatus =
        if (status == UserCouponStatus.AVAILABLE && !now.isBefore(expiresAt)) UserCouponStatus.EXPIRED else status

    private fun moveBack(now: LocalDateTime) {
        val stillValid = now.isBefore(expiresAt) && coupon.status != CouponStatus.ENDED
        move(if (stillValid) UserCouponStatus.AVAILABLE else UserCouponStatus.EXPIRED)
        reservationId = null
        paymentId = null
    }

    private fun move(next: UserCouponStatus): UserCouponStatus {
        status = next
        return next
    }

    private fun stateError(): CouponExceptionType =
        when (status) {
            UserCouponStatus.RESERVED, UserCouponStatus.USED -> CouponExceptionType.IN_USE
            UserCouponStatus.EXPIRED -> CouponExceptionType.EXPIRED
            else -> CouponExceptionType.STATE_INVALID
        }
}
