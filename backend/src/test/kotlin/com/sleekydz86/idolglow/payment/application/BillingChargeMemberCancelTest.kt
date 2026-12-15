package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.payment.domain.BillingChargeCancelBlock
import com.sleekydz86.idolglow.payment.domain.BillingChargeNotCancelableException
import com.sleekydz86.idolglow.payment.domain.BillingChargeNotFoundException
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import tools.jackson.databind.json.JsonMapper
import java.time.LocalDateTime

@DisplayName("회원 정기결제 회차 취소 실패 오류 코드")
class BillingChargeMemberCancelTest {
    private val txService = mockk<BillingChargeCancelTxService>(relaxed = true)
    private val tossClient = mockk<TossPaymentsApiClient>()
    private val chargeRepository = mockk<TossBillingChargeJpaRepository>()
    private val service = BillingChargeCancelService(txService, tossClient, chargeRepository)

    @ParameterizedTest(name = "{0} → {1}")
    @CsvSource(
        "CANCELING,BILLING_CHARGE_CANCELING",
        "ALREADY_CANCELED,BILLING_CHARGE_ALREADY_CANCELED",
        "NOT_DONE,BILLING_CHARGE_NOT_CANCELABLE",
        "EXPIRED,BILLING_CHARGE_CANCEL_EXPIRED",
    )
    @DisplayName("취소할 수 없는 회차는 사유별 오류 코드와 409 를 보낸다")
    fun blockedChargeHasDedicatedCode(
        block: BillingChargeCancelBlock,
        errorCode: String,
    ) {
        // given
        every { txService.prepare(USER_ID, CHARGE_ID, NOW) } throws
            BillingChargeNotCancelableException("취소할 수 없는 회차입니다.", block)

        // when
        val error = memberCancelError()

        // then
        assertEquals(errorCode, error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        verify(exactly = 0) { tossClient.cancel(any(), any(), any(), any()) }
    }

    @Test
    @DisplayName("없거나 남의 회차는 같은 404 BILLING_CHARGE_NOT_FOUND 를 보낸다")
    fun missingOrOthersChargeIsNotFound() {
        // given
        val notFound = BillingChargeNotFoundException("결제 회차를 찾을 수 없습니다. chargeId=$CHARGE_ID")
        every { txService.prepare(USER_ID, CHARGE_ID, NOW) } throws notFound

        // when
        val error = memberCancelError()

        // then
        assertEquals("BILLING_CHARGE_NOT_FOUND", error.getExceptionType().errorCode)
        assertEquals(404, error.getExceptionType().httpStatusCode)
        assertSame(notFound, error.cause)
    }

    @Test
    @DisplayName("토스가 취소를 거절하면 409 BILLING_CHARGE_CANCEL_REJECTED 이고 회차를 되돌린다")
    fun tossRejectionHasDedicatedCode() {
        // given
        preparedWith(TossApiResponse(400, json("""{"code":"NOT_CANCELABLE_PAYMENT"}"""), null))

        // when
        val error = memberCancelError()

        // then
        assertEquals("BILLING_CHARGE_CANCEL_REJECTED", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        verify(exactly = 1) { txService.revert(CHARGE_ID) }
    }

    @Test
    @DisplayName("토스 응답이 불확실하면 409 BILLING_CHARGE_CANCEL_PENDING 이고 회차는 되돌리지 않는다")
    fun inconclusiveTossResponseIsPending() {
        // given
        preparedWith(TossApiResponse(503, null, null))

        // when
        val error = memberCancelError()

        // then
        assertEquals("BILLING_CHARGE_CANCEL_PENDING", error.getExceptionType().errorCode)
        assertEquals(409, error.getExceptionType().httpStatusCode)
        verify(exactly = 0) { txService.revert(any()) }
    }

    private fun preparedWith(response: TossApiResponse) {
        every { txService.prepare(USER_ID, CHARGE_ID, NOW) } returns PreparedChargeCancel.Ready(CHARGE_ID, "pay-key")
        every { tossClient.cancel("pay-key", any(), null, any()) } returns response
    }

    private fun memberCancelError(): CustomException =
        assertThrows(CustomException::class.java) {
            service.cancelByMember(USER_ID, CHARGE_ID, NOW)
        }

    private fun json(text: String) = JsonMapper.builder().build().readTree(text)

    companion object {
        private const val USER_ID = 7L
        private const val CHARGE_ID = 11L
        private val NOW: LocalDateTime = LocalDateTime.of(2026, 12, 3, 16, 0)
    }
}
