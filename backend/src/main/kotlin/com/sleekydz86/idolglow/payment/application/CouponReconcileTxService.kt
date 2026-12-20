package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.coupon.application.CouponPaymentLinkService
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional

@Service
class CouponReconcileTxService(
    private val reservationPaymentLock: ReservationPaymentLock,
    private val couponPaymentLinkService: CouponPaymentLinkService,
) {
    @Transactional
    fun reconcileReserved(
        userCouponId: Long,
        paymentId: Long,
    ): Boolean {
        val payment = reservationPaymentLock.lockByPaymentId(paymentId)
        val succeeded =
            when (payment.status) {
                PaymentStatus.SUCCEEDED -> true
                in CLOSED -> false
                else -> return false
            }
        return couponPaymentLinkService.reconcileReserved(userCouponId, paymentId, succeeded)
    }

    @Transactional
    fun expireAvailable(userCouponId: Long): Boolean = couponPaymentLinkService.expireAvailable(userCouponId)

    companion object {
        private val CLOSED =
            setOf(PaymentStatus.FAILED, PaymentStatus.CANCELED, PaymentStatus.EXPIRED, PaymentStatus.REFUNDED)
    }
}
