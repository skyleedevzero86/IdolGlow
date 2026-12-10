package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.payment.domain.PaymentRefund
import com.sleekydz86.idolglow.payment.domain.PaymentRefundStatus
import com.sleekydz86.idolglow.payment.infrastructure.PaymentRefundJpaRepository
import com.sleekydz86.idolglow.productpackage.admin.application.AdminAuditService
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.springframework.dao.DataAccessResourceFailureException
import org.springframework.transaction.CannotCreateTransactionException

@DisplayName("관리자 취소 행동 기록 저장 실패")
class AdminCancelAuditRecorderTest {
    private val adminAuditService = mockk<AdminAuditService>()
    private val paymentRefundJpaRepository = mockk<PaymentRefundJpaRepository>()
    private val recorder = AdminCancelAuditRecorder(adminAuditService, paymentRefundJpaRepository)

    @DisplayName("K7 결제 취소 기록 저장이 실패해도 예외를 올리지 않는다")
    @Test
    fun paymentCancelAuditFailureIsSwallowed() {
        // given
        every { paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(7L) } returns emptyList()
        every { adminAuditService.log(any(), any(), any(), any()) } throws DataAccessResourceFailureException("저장 실패")

        // when
        assertDoesNotThrow { recorder.recordPaymentCancel(7L, 3L, null) }

        // then
        verify(exactly = 1) {
            adminAuditService.log("PAYMENT_CANCEL", "PAYMENT", 7L, "reservationId=3 refund=NONE reason=")
        }
    }

    @DisplayName("K7 기록 트랜잭션을 열지 못해도 예외를 올리지 않는다")
    @Test
    fun transactionFailureIsSwallowed() {
        // given
        every { paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(7L) } returns emptyList()
        every { adminAuditService.log(any(), any(), any(), any()) } throws CannotCreateTransactionException("연결 실패")

        // when
        assertDoesNotThrow { recorder.recordPaymentCancel(7L, 3L, "사유") }

        // then
        verify(exactly = 1) { adminAuditService.log(any(), any(), any(), any()) }
    }

    @DisplayName("K7 기록할 관리자를 찾지 못해도 예외를 올리지 않는다")
    @Test
    fun unresolvedAdminIsSwallowed() {
        // given
        every { paymentRefundJpaRepository.findFirstByReservationIdOrderByCreatedAtDesc(3L) } returns null
        every { adminAuditService.log(any(), any(), any(), any()) } throws
            CustomException(AuthExceptionType.UNAUTHENTICATED)

        // when
        assertDoesNotThrow { recorder.recordReservationCancel(3L) }

        // then
        verify(exactly = 1) { adminAuditService.log("RESERVATION_CANCEL", "RESERVATION", 3L, "refund=NONE") }
    }

    @DisplayName("K7 예약 취소 기록에서 환불 조회가 실패해도 예외를 올리지 않는다")
    @Test
    fun reservationCancelLookupFailureIsSwallowed() {
        // given
        every { paymentRefundJpaRepository.findFirstByReservationIdOrderByCreatedAtDesc(3L) } throws
            DataAccessResourceFailureException("조회 실패")

        // when
        assertDoesNotThrow { recorder.recordReservationCancel(3L) }

        // then
        verify(exactly = 0) { adminAuditService.log(any(), any(), any(), any()) }
    }

    @DisplayName("K4 환불 재시도 기록은 내용에 환불 ID 와 재시도 뒤 환불 상태를 담는다")
    @Test
    fun refundRetryAuditContainsRefundIdAndStatus() {
        // given
        val refund = mockk<PaymentRefund>()
        every { refund.id } returns 5L
        every { refund.status } returns PaymentRefundStatus.PENDING
        every { adminAuditService.log(any(), any(), any(), any()) } returns Unit

        // when
        recorder.recordRefundRetry(7L, refund)

        // then
        verify(exactly = 1) {
            adminAuditService.log("PAYMENT_REFUND_RETRY", "PAYMENT", 7L, "refundId=5 refund=PENDING")
        }
    }

    @DisplayName("K5 환불 재시도 실패 기록은 내용에 거절 사유를 담는다")
    @Test
    fun refundRetryFailureAuditContainsReason() {
        // given
        every { paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(7L) } returns emptyList()
        every { adminAuditService.log(any(), any(), any(), any()) } returns Unit

        // when
        recorder.recordRefundRetryFailed(7L, IllegalStateException("재시도할 실패 환불 이력이 없습니다."))

        // then
        verify(exactly = 1) {
            adminAuditService.log(
                "PAYMENT_REFUND_RETRY_FAILED",
                "PAYMENT",
                7L,
                "refundId=NONE refund=NONE reason=재시도할 실패 환불 이력이 없습니다.",
            )
        }
    }

    @DisplayName("K7 환불 재시도 기록 저장이 실패해도 예외를 올리지 않는다")
    @Test
    fun refundRetryAuditFailureIsSwallowed() {
        // given
        val refund = mockk<PaymentRefund>()
        every { refund.id } returns 5L
        every { refund.status } returns PaymentRefundStatus.SUCCEEDED
        every { paymentRefundJpaRepository.findAllByPaymentIdOrderByCreatedAtDesc(7L) } returns emptyList()
        every { adminAuditService.log(any(), any(), any(), any()) } throws DataAccessResourceFailureException("저장 실패")

        // when
        assertDoesNotThrow { recorder.recordRefundRetry(7L, refund) }
        assertDoesNotThrow { recorder.recordRefundRetryFailed(7L, IllegalStateException("거절")) }

        // then
        verify(exactly = 2) { adminAuditService.log(any(), any(), any(), any()) }
    }
}
