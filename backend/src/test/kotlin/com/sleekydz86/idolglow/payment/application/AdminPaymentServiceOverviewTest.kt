package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.persistence.BaseEntity
import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.payment.infrastructure.AdminPaymentQueryRepository
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDateTime

@DisplayName("관리자 결제 개요")
class AdminPaymentServiceOverviewTest {
    private val repository = mockk<AdminPaymentQueryRepository>()
    private val service =
        AdminPaymentService(
            adminPaymentQueryRepository = repository,
            paymentRefundJpaRepository = mockk(relaxed = true),
            paymentLogJpaRepository = mockk(relaxed = true),
            reservationCancelFacade = mockk(relaxed = true),
            paymentViewPolicyService = mockk(relaxed = true),
            paymentDocumentService = mockk(relaxed = true),
            adminCancelAuditRecorder = mockk(relaxed = true),
            self = mockk(relaxed = true),
        )

    @Test
    fun overviewCountsProcessingAndTenMinuteStale() {
        val items =
            listOf(
                payment(PaymentStatus.CONFIRMING, minutesAgo = 11),
                payment(PaymentStatus.CONFIRMING, minutesAgo = 1),
                payment(PaymentStatus.REFUNDING, minutesAgo = 40),
                payment(PaymentStatus.SUCCEEDED, minutesAgo = 11),
            )
        every { repository.findPayments(null, null, null, 5_000) } returns items

        val overview = service.overview(status = null, visitDate = null, productId = null)

        assertEquals(3L, overview.processingCount)
        assertEquals(2L, overview.processingStaleCount)
    }

    @Test
    @DisplayName("순매출은 승인된 결제 금액만 더하고 환불·부분 취소 금액을 빼며, 대기·실패·만료·승인 전 취소 금액은 넣지 않는다")
    fun overviewSumsOnlyApprovedPayments() {
        // given
        val items =
            listOf(
                paymentOf("1000") { },
                paymentOf("2000") { it.markConfirming() },
                paymentOf("4000") { it.markFailed("승인 실패") },
                paymentOf("8000") { it.markExpired() },
                paymentOf("16000") { it.markCanceled("승인 전 취소") },
                paymentOf("32000") { it.markSucceeded() },
                paymentOf("64000") {
                    it.markSucceeded()
                    it.markRefunding()
                },
                paymentOf("128000") {
                    it.markSucceeded()
                    it.markPartialRefund(BigDecimal("28000"))
                },
                paymentOf("256000") {
                    it.markSucceeded()
                    it.markFullRefund()
                },
            )
        every { repository.findPayments(null, null, null, 5_000) } returns items

        // when
        val overview = service.overview(status = null, visitDate = null, productId = null)

        // then
        assertAmount("480000", overview.grossAmount)
        assertAmount("284000", overview.refundedAmount)
        assertAmount("196000", overview.netAmount)
    }

    private fun assertAmount(
        expected: String,
        actual: BigDecimal,
    ) {
        assertEquals(0, BigDecimal(expected).compareTo(actual), "기대 금액 $expected, 실제 금액 $actual")
    }

    private fun paymentOf(
        amount: String,
        transition: (Payment) -> Unit,
    ): Payment {
        val reservation = mockk<com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation>(relaxed = true)
        every { reservation.totalPrice } returns BigDecimal(amount)
        val created = Payment.createPendingForToss(reservation, "pay-$amount")
        transition(created)
        return created
    }

    private fun payment(
        status: PaymentStatus,
        minutesAgo: Long,
    ): Payment {
        val reservation = mockk<com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation>(relaxed = true)
        every { reservation.totalPrice } returns BigDecimal("10000")
        val created = Payment.createPendingForToss(reservation, "pay-${status.name}-$minutesAgo")
        created.markConfirming()
        if (status == PaymentStatus.SUCCEEDED || status == PaymentStatus.REFUNDING) {
            created.markSucceeded()
        }
        if (status == PaymentStatus.REFUNDING) {
            created.markRefunding()
        }
        val field = BaseEntity::class.java.getDeclaredField("updatedAt")
        field.isAccessible = true
        field.set(created, LocalDateTime.now().minusMinutes(minutesAgo))
        return created
    }
}
