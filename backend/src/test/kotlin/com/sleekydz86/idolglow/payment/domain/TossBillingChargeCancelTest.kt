package com.sleekydz86.idolglow.payment.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertDoesNotThrow
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

@DisplayName("자동결제 회차 취소")
class TossBillingChargeCancelTest {
    private val approvedAt = LocalDateTime.of(2026, 11, 3, 9, 0)

    @DisplayName("결제일로부터 14일째까지는 취소할 수 있다")
    @Test
    fun cancelableWithin14Days() {
        // given
        val charge = doneCharge()

        // when, then
        assertDoesNotThrow { charge.assertCancelable(approvedAt.plusDays(14)) }
        assertEquals(approvedAt.plusDays(14), charge.cancelDeadline())
    }

    @DisplayName("결제일로부터 14일이 지나면 취소할 수 없다")
    @Test
    fun rejectsAfter14Days() {
        // given
        val charge = doneCharge()

        // when
        val afterDeadline = approvedAt.plusDays(14).plusSeconds(1)
        val error = assertThrows<IllegalArgumentException> { charge.assertCancelable(afterDeadline) }

        // then
        assertEquals(true, error.message!!.startsWith("카드 결제는 결제일로부터 14일이 지나면"))
    }

    @DisplayName("결제 완료가 아닌 회차는 취소할 수 없고, 취소하면 상태와 시각이 남는다")
    @Test
    fun onlyDoneCanBeCanceled() {
        // given
        val charge = doneCharge()
        val canceledAt = approvedAt.plusDays(1)

        // when
        charge.markCanceling(canceledAt)
        charge.markCanceled(canceledAt)

        // then
        assertEquals(TossBillingChargeStatus.CANCELED, charge.status)
        assertEquals(canceledAt, charge.canceledAt)
        assertThrows<IllegalArgumentException> { charge.assertCancelable(canceledAt) }
    }

    @DisplayName("결제 완료 회차만 취소 중이 되고, 취소 중에서 완료나 되돌림으로만 간다")
    @Test
    fun cancelingTransitions() {
        // given
        val completed = doneCharge()
        val reverted = doneCharge()
        val at = approvedAt.plusDays(1)

        // when
        completed.markCanceling(at)
        reverted.markCanceling(at)
        val cancelableWhileCanceling = completed.isCancelable(at)
        completed.markCanceled(at)
        reverted.revertCanceling()

        // then
        assertEquals(false, cancelableWhileCanceling)
        assertEquals(TossBillingChargeStatus.CANCELED, completed.status)
        assertEquals(TossBillingChargeStatus.DONE, reverted.status)
        assertEquals(true, reverted.isCancelable(at))
    }

    @DisplayName("취소 중이 아닌 회차는 취소 완료도 되돌림도 할 수 없다")
    @Test
    fun finishRequiresCanceling() {
        // given
        val charge = doneCharge()
        val at = approvedAt.plusDays(1)

        // when, then
        assertThrows<IllegalArgumentException> { charge.markCanceled(at) }
        assertThrows<IllegalArgumentException> { charge.revertCanceling() }
        assertEquals(TossBillingChargeStatus.DONE, charge.status)
    }

    @DisplayName("대기·실패·취소 완료·취소 중 회차는 취소 중으로 바꿀 수 없다")
    @Test
    fun cancelingRejectedOutsideDone() {
        // given
        val at = approvedAt.plusDays(1)
        val pending = pendingCharge()
        val failed = pendingCharge().also { it.markFailed("카드 거절", null) }
        val canceled =
            doneCharge().also {
                it.markCanceling(at)
                it.markCanceled(at)
            }
        val canceling = doneCharge().also { it.markCanceling(at) }

        // when
        val results = listOf(pending, failed, canceled, canceling).map { runCatching { it.markCanceling(at) } }

        // then
        assertEquals(true, results.all { it.exceptionOrNull() is IllegalArgumentException })
        assertEquals(TossBillingChargeStatus.PENDING, pending.status)
        assertEquals(TossBillingChargeStatus.FAILED, failed.status)
        assertEquals(TossBillingChargeStatus.CANCELED, canceled.status)
        assertEquals(TossBillingChargeStatus.CANCELING, canceling.status)
    }

    @DisplayName("14일이 지난 회차는 취소 중으로 바꿀 수 없다")
    @Test
    fun cancelingRejectedAfterWindow() {
        // given
        val charge = doneCharge()

        // when, then
        assertThrows<IllegalArgumentException> { charge.markCanceling(approvedAt.plusDays(14).plusSeconds(1)) }
        assertEquals(TossBillingChargeStatus.DONE, charge.status)
    }

    @DisplayName("결제 키가 없는 결제 완료 회차는 취소 기한을 보내지 않고 취소 중으로 바꿀 수 없다")
    @Test
    fun noPaymentKeyHasNoCancelDeadline() {
        // given
        val charge = pendingCharge().also { it.markDone(paymentKey = null, raw = null, approvedAt = approvedAt) }
        val at = approvedAt.plusDays(1)

        // when
        val deadline = charge.cancelDeadline()

        // then
        assertEquals(null, deadline)
        assertEquals(false, charge.isCancelable(at))
        assertThrows<IllegalArgumentException> { charge.markCanceling(at) }
        assertEquals(TossBillingChargeStatus.DONE, charge.status)
    }

    private fun pendingCharge(): TossBillingCharge =
        TossBillingCharge(
            userId = 1L,
            subscriptionId = 10L,
            billingMethod = TossBillingMethod(userId = 1L, customerKey = "idolglow-user-1", billingKey = "billing-key"),
            orderId = "sub-10-pending",
            orderName = "IdolGlow Glow Pass 3개월",
            amount = 13_900L,
        )

    private fun doneCharge(): TossBillingCharge {
        val method =
            TossBillingMethod(
                userId = 1L,
                customerKey = "idolglow-user-1",
                billingKey = "billing-key",
            )
        return TossBillingCharge(
            userId = 1L,
            subscriptionId = 10L,
            billingMethod = method,
            orderId = "sub-10-202611",
            orderName = "IdolGlow Glow Pass 3개월",
            amount = 13_900L,
        ).also { it.markDone(paymentKey = "pay-key", raw = null, approvedAt = approvedAt) }
    }
}
