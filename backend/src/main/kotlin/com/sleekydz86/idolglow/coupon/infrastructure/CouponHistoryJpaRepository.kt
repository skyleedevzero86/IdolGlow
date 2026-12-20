package com.sleekydz86.idolglow.coupon.infrastructure

import com.sleekydz86.idolglow.coupon.domain.CouponHistory
import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import org.springframework.data.jpa.repository.JpaRepository

interface CouponHistoryJpaRepository : JpaRepository<CouponHistory, Long> {
    fun findAllByUserCouponIdOrderByIdAsc(userCouponId: Long): List<CouponHistory>

    fun existsByUserCouponIdAndEventTypeAndPaymentIdAndRefundId(
        userCouponId: Long,
        eventType: CouponHistoryEvent,
        paymentId: Long,
        refundId: Long,
    ): Boolean
}
