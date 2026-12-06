package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.PaymentRefund
import org.springframework.stereotype.Service

@Service
class AdminPaymentRefundRetryService(
    private val paymentRefundService: PaymentRefundService,
    private val adminCancelAuditRecorder: AdminCancelAuditRecorder,
) {
    fun retry(paymentId: Long): PaymentRefund {
        val refund = retryOrRecordFailure(paymentId)
        adminCancelAuditRecorder.recordRefundRetry(paymentId, refund)
        return refund
    }

    private fun retryOrRecordFailure(paymentId: Long): PaymentRefund =
        try {
            paymentRefundService.adminRetryLastFailedRefund(paymentId)
        } catch (error: IllegalStateException) {
            adminCancelAuditRecorder.recordRefundRetryFailed(paymentId, error)
            throw error
        } catch (error: IllegalArgumentException) {
            adminCancelAuditRecorder.recordRefundRetryFailed(paymentId, error)
            throw error
        }
}
