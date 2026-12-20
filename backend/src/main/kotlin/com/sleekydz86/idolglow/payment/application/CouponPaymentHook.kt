package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.coupon.application.CouponPaymentLinkService
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import org.springframework.stereotype.Component

@Component
class CouponPaymentHook(
    private val couponPaymentLinkService: CouponPaymentLinkService,
) {
    fun sync(payment: Payment) {
        when (payment.status) {
            PaymentStatus.FAILED, PaymentStatus.CANCELED, PaymentStatus.EXPIRED ->
                couponPaymentLinkService.onPaymentClosed(payment.reservation.id, payment.id, payment.status.name)
            PaymentStatus.SUCCEEDED -> couponPaymentLinkService.onPaymentSucceeded(payment.reservation.id, payment.id)
            else -> Unit
        }
    }

    fun refunded(
        payment: Payment,
        refundId: Long,
    ) {
        if (payment.status != PaymentStatus.REFUNDED) return
        couponPaymentLinkService.onRefunded(payment.reservation.id, payment.id, refundId)
    }
}
