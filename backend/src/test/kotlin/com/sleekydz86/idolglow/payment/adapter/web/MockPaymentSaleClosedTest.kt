package com.sleekydz86.idolglow.payment.adapter.web

import com.sleekydz86.idolglow.global.infrastructure.exception.GlobalExceptionAdvice
import com.sleekydz86.idolglow.payment.application.ReservationPaymentService
import com.sleekydz86.idolglow.payment.application.dto.SaleCheckedPayment
import com.sleekydz86.idolglow.payment.domain.Payment
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.http.MediaType
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.MockMvcBuilders

@DisplayName("모의 결제 웹훅 판매 마감")
class MockPaymentSaleClosedTest {
    @Test
    @DisplayName("D3 모의 결제 성공이 판매 마감 뒤에 오면 409 PRODUCT_NOT_ON_SALE 를 돌려준다")
    fun saleClosedReturnsConflict() {
        // given
        val service = mockk<ReservationPaymentService>()
        every { service.requireMockPayment("pay_mock") } just runs
        every { service.handleMockPaymentSucceeded("pay_mock") } returns
            SaleCheckedPayment(mockk<Payment>(relaxed = true), saleClosed = true)
        val mockMvc =
            MockMvcBuilders
                .standaloneSetup(PaymentController(service, SECRET))
                .setControllerAdvice(GlobalExceptionAdvice())
                .build()

        // when
        val result =
            mockMvc.perform(
                post("/payments/mock/webhook")
                    .header("X-Mock-Payment-Secret", SECRET)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"paymentReference":"pay_mock","status":"SUCCEEDED"}"""),
            )

        // then
        result
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("PRODUCT_NOT_ON_SALE"))
    }

    private companion object {
        const val SECRET = "mock-secret"
    }
}
