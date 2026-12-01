package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.productpackage.reservation.domain.ReservationStatus
import org.springframework.stereotype.Service
import java.time.LocalDateTime

@Service
class PaymentViewPolicyService(
    private val glowPassBenefitPolicy: GlowPassBenefitPolicy,
) {
    fun canAdminCancel(
        payment: Payment,
        now: LocalDateTime = LocalDateTime.now(),
    ): Boolean {
        if (payment.reservation.status == ReservationStatus.CANCELED) {
            return false
        }
        return when (payment.status) {
            PaymentStatus.PENDING -> true
            PaymentStatus.SUCCEEDED -> adminCancelDeadline(payment)?.let { !it.isBefore(now) } ?: false
            else -> false
        }
    }

    fun userCancelDeadline(
        payment: Payment,
        now: LocalDateTime = LocalDateTime.now(),
    ): LocalDateTime? {
        if (payment.status != PaymentStatus.SUCCEEDED) {
            return null
        }
        return glowPassBenefitPolicy.freeCancelDeadline(
            payment.reservation.userId,
            payment.reservation,
            payment.approvedAt,
            now,
        )
    }

    fun canUserCancel(
        payment: Payment,
        now: LocalDateTime = LocalDateTime.now(),
    ): Boolean {
        val deadline = userCancelDeadline(payment, now) ?: return false
        return payment.reservation.status != ReservationStatus.CANCELED && !deadline.isBefore(now)
    }

    private fun adminCancelDeadline(payment: Payment): LocalDateTime? =
        if (payment.status == PaymentStatus.SUCCEEDED) {
            (payment.approvedAt ?: payment.createdAt)?.plusDays(ADMIN_CANCEL_WINDOW_DAYS)
        } else {
            null
        }

    fun receiptAvailable(payment: Payment): Boolean =
        payment.status in
            setOf(
                PaymentStatus.SUCCEEDED,
                PaymentStatus.REFUNDING,
                PaymentStatus.CANCELED,
                PaymentStatus.REFUNDED,
                PaymentStatus.PARTIAL_CANCELED,
            )

    companion object {
        const val ADMIN_CANCEL_WINDOW_DAYS = 14L
    }
}
