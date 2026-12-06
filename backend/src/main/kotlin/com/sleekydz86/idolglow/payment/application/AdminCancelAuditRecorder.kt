package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.payment.domain.PaymentRefund
import com.sleekydz86.idolglow.payment.infrastructure.PaymentRefundJpaRepository
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import org.slf4j.LoggerFactory
import org.springframework.dao.DataAccessException
import org.springframework.stereotype.Component
import org.springframework.transaction.TransactionException

@Component
class AdminCancelAuditRecorder(
    private val adminAuditService: AdminAuditService,
    private val paymentRefundJpaRepository: PaymentRefundJpaRepository,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    fun recordPaymentCancel(
        paymentId: Long,
        reservationId: Long,
        reason: String?,
    ) {
        guarded(ACTION_PAYMENT_CANCEL, paymentId) {
            val refund = paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(paymentId).firstOrNull()
            val detail = "reservationId=$reservationId ${refundResult(refund)} reason=${reason?.trim().orEmpty()}"
            adminAuditService.log(ACTION_PAYMENT_CANCEL, TARGET_PAYMENT, paymentId, detail)
        }
    }

    fun recordReservationCancel(reservationId: Long) {
        guarded(ACTION_RESERVATION_CANCEL, reservationId) {
            val refund = paymentRefundJpaRepository.findFirstByReservationIdOrderByCreatedAtDesc(reservationId)
            adminAuditService.log(ACTION_RESERVATION_CANCEL, TARGET_RESERVATION, reservationId, refundResult(refund))
        }
    }

    fun recordRefundRetry(
        paymentId: Long,
        refund: PaymentRefund,
    ) {
        guarded(ACTION_REFUND_RETRY, paymentId) {
            val detail = "refundId=${refund.id} ${refundResult(refund)}"
            adminAuditService.log(ACTION_REFUND_RETRY, TARGET_PAYMENT, paymentId, detail)
        }
    }

    fun recordRefundRetryFailed(
        paymentId: Long,
        error: RuntimeException,
    ) {
        guarded(ACTION_REFUND_RETRY_FAILED, paymentId) {
            val refund = paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(paymentId).firstOrNull()
            val refundId = refund?.id ?: REFUND_NONE
            val detail = "refundId=$refundId ${refundResult(refund)} reason=${error.message.orEmpty()}"
            adminAuditService.log(ACTION_REFUND_RETRY_FAILED, TARGET_PAYMENT, paymentId, detail)
        }
    }

    private fun guarded(
        actionCode: String,
        targetId: Long,
        write: () -> Unit,
    ) {
        try {
            write()
        } catch (error: DataAccessException) {
            logFailure(actionCode, targetId, error)
        } catch (error: TransactionException) {
            logFailure(actionCode, targetId, error)
        } catch (error: CustomException) {
            logFailure(actionCode, targetId, error)
        }
    }

    private fun logFailure(
        actionCode: String,
        targetId: Long,
        error: RuntimeException,
    ) {
        log.error("관리자 취소 행동 기록 저장 실패 action={} targetId={}", actionCode, targetId, error)
    }

    private fun refundResult(refund: PaymentRefund?): String = "refund=${refund?.status?.name ?: REFUND_NONE}"

    companion object {
        const val ACTION_PAYMENT_CANCEL = "PAYMENT_CANCEL"
        const val ACTION_RESERVATION_CANCEL = "RESERVATION_CANCEL"
        const val ACTION_REFUND_RETRY = "PAYMENT_REFUND_RETRY"
        const val ACTION_REFUND_RETRY_FAILED = "PAYMENT_REFUND_RETRY_FAILED"
        const val TARGET_PAYMENT = "PAYMENT"
        const val TARGET_RESERVATION = "RESERVATION"
        const val REFUND_NONE = "NONE"
    }
}
