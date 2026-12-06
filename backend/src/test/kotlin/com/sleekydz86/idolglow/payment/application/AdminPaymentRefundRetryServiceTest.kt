package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.PaymentRefund
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.dao.DataAccessResourceFailureException

@DisplayName("관리자 환불 재시도 행동 기록")
class AdminPaymentRefundRetryServiceTest {
    private val paymentRefundService = mockk<PaymentRefundService>()
    private val adminCancelAuditRecorder = mockk<AdminCancelAuditRecorder>(relaxed = true)
    private val service = AdminPaymentRefundRetryService(paymentRefundService, adminCancelAuditRecorder)

    @DisplayName("K4 재시도가 끝나면 그 환불로 재시도 기록을 한 번 남기고 같은 환불을 돌려준다")
    @Test
    fun recordsRetryAfterSuccess() {
        // given
        val refund = mockk<PaymentRefund>()
        every { paymentRefundService.adminRetryLastFailedRefund(PAYMENT_ID) } returns refund

        // when
        val result = service.retry(PAYMENT_ID)

        // then
        assertThat(result).isSameAs(refund)
        verify(exactly = 1) { adminCancelAuditRecorder.recordRefundRetry(PAYMENT_ID, refund) }
        verify(exactly = 0) { adminCancelAuditRecorder.recordRefundRetryFailed(any(), any()) }
    }

    @DisplayName("K5 재시도할 환불 이력이 없어 거절되면 실패 기록을 남기고 같은 예외를 다시 던진다")
    @Test
    fun recordsFailureAndRethrowsIllegalState() {
        // given
        val error = IllegalStateException("재시도할 실패 환불 이력이 없습니다.")
        every { paymentRefundService.adminRetryLastFailedRefund(PAYMENT_ID) } throws error

        // when // then
        assertThatThrownBy { service.retry(PAYMENT_ID) }.isSameAs(error)
        verify(exactly = 1) { adminCancelAuditRecorder.recordRefundRetryFailed(PAYMENT_ID, error) }
        verify(exactly = 0) { adminCancelAuditRecorder.recordRefundRetry(any(), any()) }
    }

    @DisplayName("K5 결제 키가 없어 거절되면 실패 기록을 남기고 같은 예외를 다시 던진다")
    @Test
    fun recordsFailureAndRethrowsIllegalArgument() {
        // given
        val error = IllegalArgumentException("토스 paymentKey가 없습니다.")
        every { paymentRefundService.adminRetryLastFailedRefund(PAYMENT_ID) } throws error

        // when // then
        assertThatThrownBy { service.retry(PAYMENT_ID) }.isSameAs(error)
        verify(exactly = 1) { adminCancelAuditRecorder.recordRefundRetryFailed(PAYMENT_ID, error) }
        verify(exactly = 0) { adminCancelAuditRecorder.recordRefundRetry(any(), any()) }
    }

    @DisplayName("K5 DB 오류처럼 거절이 아닌 예외는 기록하지 않고 같은 예외를 그대로 올린다")
    @Test
    fun rethrowsOtherErrorsWithoutAudit() {
        // given
        val error = DataAccessResourceFailureException("연결 실패")
        every { paymentRefundService.adminRetryLastFailedRefund(PAYMENT_ID) } throws error

        // when // then
        assertThatThrownBy { service.retry(PAYMENT_ID) }.isSameAs(error)
        verify(exactly = 0) { adminCancelAuditRecorder.recordRefundRetryFailed(any(), any()) }
        verify(exactly = 0) { adminCancelAuditRecorder.recordRefundRetry(any(), any()) }
    }

    companion object {
        private const val PAYMENT_ID = 7L
    }
}
