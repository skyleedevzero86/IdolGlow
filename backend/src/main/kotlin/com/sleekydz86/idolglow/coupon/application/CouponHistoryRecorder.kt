package com.sleekydz86.idolglow.coupon.application

import com.sleekydz86.idolglow.coupon.domain.CouponHistory
import com.sleekydz86.idolglow.coupon.domain.CouponHistoryEvent
import com.sleekydz86.idolglow.coupon.domain.UserCoupon
import com.sleekydz86.idolglow.coupon.domain.UserCouponStatus
import com.sleekydz86.idolglow.coupon.infrastructure.CouponHistoryJpaRepository
import org.springframework.stereotype.Component
import java.time.LocalDateTime

data class CouponEventRef(
    val reservationId: Long = 0L,
    val paymentId: Long = 0L,
    val refundId: Long = 0L,
)

@Component
class CouponHistoryRecorder(
    private val couponHistoryJpaRepository: CouponHistoryJpaRepository,
) {
    fun record(
        userCoupon: UserCoupon,
        event: CouponHistoryEvent,
        fromStatus: UserCouponStatus?,
        ref: CouponEventRef,
        actor: String,
        now: LocalDateTime,
        reason: String? = null,
    ) {
        couponHistoryJpaRepository.save(
            CouponHistory(
                userCouponId = userCoupon.id,
                eventType = event,
                fromStatus = fromStatus,
                toStatus = userCoupon.status,
                reservationId = ref.reservationId,
                paymentId = ref.paymentId,
                refundId = ref.refundId,
                actor = actor,
                reason = reason?.take(REASON_MAX),
                createdAt = now,
            ),
        )
    }

    companion object {
        const val SYSTEM = "SYSTEM"
        private const val REASON_MAX = 200

        fun user(userId: Long): String = "USER:$userId"

        fun admin(userId: Long): String = "ADMIN:$userId"
    }
}
