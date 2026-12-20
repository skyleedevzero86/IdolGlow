package com.sleekydz86.idolglow.coupon.domain

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.GeneratedValue
import jakarta.persistence.GenerationType
import jakarta.persistence.Id
import jakarta.persistence.Table
import jakarta.persistence.UniqueConstraint
import java.time.LocalDateTime

@Entity
@Table(
    name = "coupon_histories",
    uniqueConstraints = [
        UniqueConstraint(
            name = "uk_coupon_histories_event",
            columnNames = ["user_coupon_id", "event_type", "payment_id", "refund_id"],
        ),
    ],
)
class CouponHistory(
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    val id: Long = 0L,
    @Column(name = "user_coupon_id", nullable = false)
    val userCouponId: Long,
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, length = 20)
    val eventType: CouponHistoryEvent,
    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 20)
    val fromStatus: UserCouponStatus?,
    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 20)
    val toStatus: UserCouponStatus,
    @Column(name = "reservation_id", nullable = false)
    val reservationId: Long = 0L,
    @Column(name = "payment_id", nullable = false)
    val paymentId: Long = 0L,
    @Column(name = "refund_id", nullable = false)
    val refundId: Long = 0L,
    @Column(nullable = false, length = 40)
    val actor: String,
    @Column(length = 200)
    val reason: String? = null,
    @Column(name = "created_at", nullable = false)
    val createdAt: LocalDateTime,
)
