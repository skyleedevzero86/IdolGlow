package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.Payment
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.productpackage.product.domain.Product
import com.sleekydz86.idolglow.productpackage.reservation.domain.Reservation
import io.mockk.every
import io.mockk.mockk
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalDateTime

@DisplayName("결제 화면 정책")
class PaymentViewPolicyServiceTest {
    private val membershipQuery = mockk<MembershipQuery> { every { isActive(any(), any()) } returns false }
    private val policy =
        PaymentViewPolicyService(
            GlowPassBenefitPolicy(
                membershipQuery = membershipQuery,
                publicOpenDaysBefore = 7,
                earlyBookingHours = 24,
                freeCancelDaysMember = 1,
                freeCancelDaysNormal = 3,
            ),
        )

    @DisplayName("환불 처리 중 결제도 영수증을 받을 수 있다")
    @Test
    fun receiptAvailableIncludesRefunding() {
        // given
        val refunding = samplePayment()
        refunding.markSucceeded()
        refunding.markRefunding()
        val pending = samplePayment()

        // when
        val refundingReceipt = policy.receiptAvailable(refunding)
        val pendingReceipt = policy.receiptAvailable(pending)

        // then
        assertTrue(refundingReceipt)
        assertEquals(PaymentStatus.REFUNDING, refunding.status)
        assertFalse(pendingReceipt)
    }

    @DisplayName("방문 3일 전이 지난 뒤 결제한 단기간 예약은 결제 뒤 24시간까지 취소할 수 있다")
    @Test
    fun shortNoticeBookingCancelableForTwentyFourHours() {
        // given
        val payment = samplePayment(visitInDays = 3)
        val visitAt = LocalDateTime.of(payment.reservation.visitDate, payment.reservation.visitStartTime)
        val paidAt = visitAt.minusHours(30)
        payment.markSucceeded(paidAt)

        // when
        val deadline = policy.userCancelDeadline(payment, paidAt)
        val inside = policy.canUserCancel(payment, paidAt.plusHours(23))
        val outside = policy.canUserCancel(payment, paidAt.plusHours(25))

        // then
        assertEquals(paidAt.plusHours(24), deadline)
        assertTrue(inside)
        assertFalse(outside)
    }

    @DisplayName("결제 뒤 24시간보다 체험 시작이 빠르면 단기간 예약은 체험 시작 전까지만 취소할 수 있다")
    @Test
    fun shortNoticeBookingCapsAtExperienceStart() {
        // given
        val payment = samplePayment(visitInDays = 3)
        val visitAt = LocalDateTime.of(payment.reservation.visitDate, payment.reservation.visitStartTime)
        val paidAt = visitAt.minusHours(10)
        payment.markSucceeded(paidAt)

        // when
        val deadline = policy.userCancelDeadline(payment, paidAt)
        val afterStart = policy.canUserCancel(payment, visitAt.plusMinutes(1))

        // then
        assertEquals(visitAt, deadline)
        assertFalse(afterStart)
    }

    @DisplayName("방문이 3일보다 많이 남은 체험 결제는 취소할 수 있다고 보이고 기한은 방문 3일 전이다")
    @Test
    fun experienceCancelableBeforeDeadline() {
        // given
        val payment = samplePayment(visitInDays = 5)
        payment.markSucceeded()
        val visitAt = LocalDateTime.of(payment.reservation.visitDate, payment.reservation.visitStartTime)

        // when
        val deadline = policy.userCancelDeadline(payment)
        val cancelable = policy.canUserCancel(payment)

        // then
        assertEquals(visitAt.minusDays(3), deadline)
        assertTrue(cancelable)
    }

    private fun samplePayment(visitInDays: Long = 3): Payment {
        val visitDate = LocalDate.now().plusDays(visitInDays)
        val product =
            Product.createWithTimeSlots(
                name = "테스트 상품",
                description = "설명",
                options = emptyList(),
                tagNames = emptyList(),
                slotStartDate = visitDate,
                slotEndDate = visitDate,
            )
        val slot = product.reservationSlots.first()
        val expiresAt = LocalDateTime.now().plusMinutes(15)
        slot.hold(reservationId = 1L, expiresAt = expiresAt)
        val reservation =
            Reservation(
                id = 1L,
                reservationSlot = slot,
                userId = 10L,
                visitDate = slot.reservationDate,
                visitStartTime = slot.startTime,
                visitEndTime = slot.endTime,
                totalPrice = BigDecimal("35000"),
            ).request(expiresAt)
        return Payment.createMock(reservation, "pay_receipt")
    }
}
