package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.payment.application.AdminPaymentRefundRetryService
import com.sleekydz86.idolglow.payment.application.AdminPaymentService
import com.sleekydz86.idolglow.payment.application.PaymentRefundService
import com.sleekydz86.idolglow.payment.domain.PaymentRefund
import com.sleekydz86.idolglow.payment.domain.PaymentRefundStatus
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

@DisplayName("관리자 결제 조회")
class AdminPaymentRefundControllerTest {
    private val adminPaymentService = mockk<AdminPaymentService>()
    private val adminPaymentRefundRetryService = mockk<AdminPaymentRefundRetryService>()
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .standaloneSetup(
                    AdminPaymentRefundController(
                        adminPaymentService = adminPaymentService,
                        paymentRefundService = mockk<PaymentRefundService>(relaxed = true),
                        adminPaymentRefundRetryService = adminPaymentRefundRetryService,
                    ),
                ).setControllerAdvice(GlobalExceptionAdvice())
                .build()
    }

    @Test
    fun adminPaymentsFilterConfirming() {
        every {
            adminPaymentService.findPayments(PaymentStatus.CONFIRMING, null, null, 50)
        } returns emptyList()

        mockMvc
            .perform(get("/admin/payments").param("status", "CONFIRMING"))
            .andExpect(status().isOk)

        verify {
            adminPaymentService.findPayments(
                status = PaymentStatus.CONFIRMING,
                visitDate = null,
                productId = null,
                size = 50,
            )
        }
    }

    @DisplayName("K10 환불 재시도가 끝나면 200 과 재시도 뒤 환불 상태를 돌려준다")
    @Test
    fun refundRetryReturnsRefund() {
        // given
        val refund = mockk<PaymentRefund>(relaxed = true)
        every { refund.id } returns 5L
        every { refund.payment.id } returns 7L
        every { refund.reservation.id } returns 3L
        every { refund.status } returns PaymentRefundStatus.PENDING
        every { adminPaymentRefundRetryService.retry(7L) } returns refund

        // when // then
        mockMvc
            .perform(post("/admin/payments/7/refunds/retry"))
            .andExpect(status().isOk)
            .andExpect(jsonPath("\$.refundId").value(5))
            .andExpect(jsonPath("\$.paymentId").value(7))
            .andExpect(jsonPath("\$.status").value("PENDING"))
        verify(exactly = 1) { adminPaymentRefundRetryService.retry(7L) }
    }

    @DisplayName("K10 재시도할 환불 이력이 없으면 409 와 오류 코드 CONFLICT 로 답한다")
    @Test
    fun refundRetryWithoutFailedRefundIsConflict() {
        // given
        every { adminPaymentRefundRetryService.retry(7L) } throws IllegalStateException("재시도할 실패 환불 이력이 없습니다.")

        // when // then
        mockMvc
            .perform(post("/admin/payments/7/refunds/retry"))
            .andExpect(status().isConflict)
            .andExpect(jsonPath("\$.errorCode").value("CONFLICT"))
            .andExpect(jsonPath("\$.message").value("재시도할 실패 환불 이력이 없습니다."))
    }

    @DisplayName("K10 토스 결제가 아니어서 거절되면 400 과 오류 코드 BAD_REQUEST 로 답한다")
    @Test
    fun refundRetryRejectedIsBadRequest() {
        // given
        every { adminPaymentRefundRetryService.retry(7L) } throws IllegalArgumentException("토스 결제만 PG 재시도할 수 있습니다.")

        // when // then
        mockMvc
            .perform(post("/admin/payments/7/refunds/retry"))
            .andExpect(status().isBadRequest)
            .andExpect(jsonPath("\$.errorCode").value("BAD_REQUEST"))
            .andExpect(jsonPath("\$.message").value("토스 결제만 PG 재시도할 수 있습니다."))
    }
}
