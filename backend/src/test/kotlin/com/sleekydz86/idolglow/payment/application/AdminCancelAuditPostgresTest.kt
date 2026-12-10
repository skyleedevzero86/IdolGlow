package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.payment.domain.PaymentRefundStatus
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.productpackage.admin.application.AdminReservationService
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCancelFacade
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken
import org.springframework.security.core.authority.SimpleGrantedAuthority
import org.springframework.security.core.context.SecurityContextHolder
import tools.jackson.databind.ObjectMapper

@DisplayName("관리자 취소 행동 기록 PostgreSQL")
class AdminCancelAuditPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var fixture: PostgresReservationFixture

    @Autowired
    private lateinit var reservationPaymentService: ReservationPaymentService

    @Autowired
    private lateinit var adminPaymentService: AdminPaymentService

    @Autowired
    private lateinit var adminReservationService: AdminReservationService

    @Autowired
    private lateinit var adminPaymentRefundRetryService: AdminPaymentRefundRetryService

    @Autowired
    private lateinit var reservationCancelFacade: ReservationCancelFacade

    @Autowired
    private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    @AfterEach
    fun clearSecurity() {
        SecurityContextHolder.clearContext()
    }

    @DisplayName("K1·K8 관리자 결제 취소는 PAYMENT_CANCEL 을 남기고 내용에 예약 ID·환불 결과·사유만 담는다")
    @Test
    fun adminPaymentCancelWritesAudit() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)

        // when
        adminPaymentService.cancelPayment(paid.paymentId, " 고객 요청 ")

        // then
        assertEquals(PaymentStatus.REFUNDING.name, paymentStatus(paid.paymentId))
        assertEquals(
            listOf("reservationId=${paid.reservationId} refund=PENDING reason=고객 요청"),
            auditDetails("PAYMENT_CANCEL", "PAYMENT", paid.paymentId),
        )
        assertFalse(auditDetails("PAYMENT_CANCEL", "PAYMENT", paid.paymentId).single().contains(paid.paymentKey))
    }

    @DisplayName("K2 관리자 예약 취소 기록은 내용에 환불 결과를 담는다")
    @Test
    fun adminReservationCancelWritesRefundResult() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)

        // when
        adminReservationService.cancelReservation(paid.reservationId)

        // then
        assertEquals(listOf("refund=PENDING"), auditDetails("RESERVATION_CANCEL", "RESERVATION", paid.reservationId))
    }

    @DisplayName("K3 결제 전 예약을 관리자가 취소하면 환불 결과는 NONE 이다")
    @Test
    fun adminReservationCancelWithoutRefundWritesNone() {
        // given
        val user = fixture.persistUser()
        val created = fixture.createReservation(user.id, fixture.persistOpenSlot())
        loginAsAdmin(user.id)

        // when
        adminReservationService.cancelReservation(created.id)

        // then
        assertEquals(listOf("refund=NONE"), auditDetails("RESERVATION_CANCEL", "RESERVATION", created.id))
    }

    @DisplayName("K6 이미 취소한 결제를 다시 취소하면 거절하고 기록을 더 남기지 않는다")
    @Test
    fun rejectedPaymentCancelWritesNoAudit() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)
        adminPaymentService.cancelPayment(paid.paymentId, "첫 취소")

        // when
        assertThrows<IllegalArgumentException> { adminPaymentService.cancelPayment(paid.paymentId, "다시 취소") }

        // then
        assertEquals(PaymentStatus.REFUNDING.name, paymentStatus(paid.paymentId))
        assertEquals(1, auditDetails("PAYMENT_CANCEL", "PAYMENT", paid.paymentId).size)
    }

    @DisplayName("K9 회원이 직접 취소하면 관리자 행동 기록을 남기지 않는다")
    @Test
    fun userCancelWritesNoAdminAudit() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)

        // when
        reservationCancelFacade.cancelByUser(paid.reservationId, paid.userId)

        // then
        assertEquals(emptyList<String>(), auditDetails("RESERVATION_CANCEL", "RESERVATION", paid.reservationId))
        assertEquals(emptyList<String>(), auditDetails("PAYMENT_CANCEL", "PAYMENT", paid.paymentId))
    }

    @DisplayName("K4·K8 실패한 환불을 관리자가 재시도하면 PAYMENT_REFUND_RETRY 를 남기고 내용에 새 환불 ID 와 상태만 담는다")
    @Test
    fun adminRefundRetryWritesAudit() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)
        adminPaymentService.cancelPayment(paid.paymentId, "첫 취소")
        jdbcTemplate.update("update payment_refunds set status = 'FAILED' where payment_id = ?", paid.paymentId)
        every { tossPaymentsApiClient.getPayment(paid.paymentKey) } returns TossApiResponse(0, null, null)

        // when
        val retried = adminPaymentRefundRetryService.retry(paid.paymentId)

        // then
        assertEquals(PaymentRefundStatus.PENDING, retried.status)
        assertEquals(listOf("FAILED", "PENDING"), refundStatuses(paid.paymentId))
        assertEquals(
            listOf("refundId=${retried.id} refund=PENDING"),
            auditDetails("PAYMENT_REFUND_RETRY", "PAYMENT", paid.paymentId),
        )
        assertEquals(emptyList<String>(), auditDetails("PAYMENT_REFUND_RETRY_FAILED", "PAYMENT", paid.paymentId))
        assertFalse(auditDetails("PAYMENT_REFUND_RETRY", "PAYMENT", paid.paymentId).single().contains(paid.paymentKey))
    }

    @DisplayName("K5 환불 이력이 없는 결제를 재시도하면 거절하고 PAYMENT_REFUND_RETRY_FAILED 를 남기며 결제는 그대로다")
    @Test
    fun adminRefundRetryWithoutRefundWritesFailureAudit() {
        // given
        val paid = paidReservation()
        loginAsAdmin(paid.userId)

        // when
        val error = assertThrows<IllegalStateException> { adminPaymentRefundRetryService.retry(paid.paymentId) }

        // then
        assertEquals("재시도할 실패 환불 이력이 없습니다.", error.message)
        assertEquals(PaymentStatus.SUCCEEDED.name, paymentStatus(paid.paymentId))
        assertEquals(emptyList<String>(), refundStatuses(paid.paymentId))
        assertEquals(
            listOf("refundId=NONE refund=NONE reason=재시도할 실패 환불 이력이 없습니다."),
            auditDetails("PAYMENT_REFUND_RETRY_FAILED", "PAYMENT", paid.paymentId),
        )
        assertEquals(emptyList<String>(), auditDetails("PAYMENT_REFUND_RETRY", "PAYMENT", paid.paymentId))
    }

    @DisplayName("K5 재시도 준비가 끝난 뒤 예외가 나면 실패 기록에 새 환불 ID 와 그 상태를 담는다")
    @Test
    fun adminRefundRetryFailingAfterPrepareWritesRefundState() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)
        adminPaymentService.cancelPayment(paid.paymentId, "첫 취소")
        jdbcTemplate.update("update payment_refunds set status = 'FAILED' where payment_id = ?", paid.paymentId)
        every { tossPaymentsApiClient.getPayment(paid.paymentKey) } throws IllegalStateException("조회 실패")

        // when
        val error = assertThrows<IllegalStateException> { adminPaymentRefundRetryService.retry(paid.paymentId) }

        // then
        assertEquals("조회 실패", error.message)
        assertEquals(listOf("FAILED", "PENDING"), refundStatuses(paid.paymentId))
        assertEquals(
            listOf("refundId=${latestRefundId(paid.paymentId)} refund=PENDING reason=조회 실패"),
            auditDetails("PAYMENT_REFUND_RETRY_FAILED", "PAYMENT", paid.paymentId),
        )
        assertEquals(emptyList<String>(), auditDetails("PAYMENT_REFUND_RETRY", "PAYMENT", paid.paymentId))
    }

    @DisplayName("K5 환불 결과를 기다리는 결제를 재시도하면 거절하고 환불을 더 만들지 않으며 실패 기록에 기다리는 환불을 담는다")
    @Test
    fun adminRefundRetryWhilePendingIsRejected() {
        // given
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)
        adminPaymentService.cancelPayment(paid.paymentId, "첫 취소")

        // when
        val error = assertThrows<IllegalStateException> { adminPaymentRefundRetryService.retry(paid.paymentId) }

        // then
        assertEquals("이미 환불 결과를 기다리는 중입니다.", error.message)
        assertEquals(listOf("PENDING"), refundStatuses(paid.paymentId))
        assertEquals(PaymentStatus.REFUNDING.name, paymentStatus(paid.paymentId))
        assertEquals(
            listOf("refundId=${latestRefundId(paid.paymentId)} refund=PENDING reason=이미 환불 결과를 기다리는 중입니다."),
            auditDetails("PAYMENT_REFUND_RETRY_FAILED", "PAYMENT", paid.paymentId),
        )
    }

    @DisplayName("K4 토스가 결제 완료로 답한 실패 환불을 재시도해 취소가 성공하면 환불은 성공, 결제는 환불 완료가 된다")
    @Test
    fun adminRefundRetrySucceedsThroughTossCancel() {
        // given
        val paid = failedRefundPayment()
        every { tossPaymentsApiClient.getPayment(paid.paymentKey) } returns toss(DONE_BODY)
        every { tossPaymentsApiClient.cancel(paid.paymentKey, any(), null, any()) } returns toss(CANCELED_BODY)

        // when
        val retried = adminPaymentRefundRetryService.retry(paid.paymentId)

        // then
        assertEquals(PaymentRefundStatus.SUCCEEDED, retried.status)
        assertEquals(listOf("FAILED", "SUCCEEDED"), refundStatuses(paid.paymentId))
        assertEquals(PaymentStatus.REFUNDED.name, paymentStatus(paid.paymentId))
        assertEquals(
            listOf("refundId=${retried.id} refund=SUCCEEDED"),
            auditDetails("PAYMENT_REFUND_RETRY", "PAYMENT", paid.paymentId),
        )
        verify(exactly = 2) { tossPaymentsApiClient.cancel(paid.paymentKey, any(), null, any()) }
    }

    @DisplayName("K4 토스에서 이미 전액 취소된 결제를 재시도하면 취소를 다시 부르지 않고 환불 성공으로 맞춘다")
    @Test
    fun adminRefundRetryReconcilesAlreadyCanceledPayment() {
        // given
        val paid = failedRefundPayment()
        every { tossPaymentsApiClient.getPayment(paid.paymentKey) } returns toss(CANCELED_BODY)

        // when
        val retried = adminPaymentRefundRetryService.retry(paid.paymentId)

        // then
        assertEquals(PaymentRefundStatus.SUCCEEDED, retried.status)
        assertEquals(listOf("FAILED", "SUCCEEDED"), refundStatuses(paid.paymentId))
        assertEquals(PaymentStatus.REFUNDED.name, paymentStatus(paid.paymentId))
        verify(exactly = 1) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    private fun failedRefundPayment(): PaidReservation {
        val paid = paidReservation()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } throws IllegalStateException("환불 호출 실패")
        loginAsAdmin(paid.userId)
        adminPaymentService.cancelPayment(paid.paymentId, "첫 취소")
        jdbcTemplate.update("update payment_refunds set status = 'FAILED' where payment_id = ?", paid.paymentId)
        return paid
    }

    private fun toss(body: String): TossApiResponse = TossApiResponse(OK, ObjectMapper().readTree(body), body)

    private fun latestRefundId(paymentId: Long): Long =
        jdbcTemplate.queryForObject(
            "select max(id) from payment_refunds where payment_id = ?",
            Long::class.java,
            paymentId,
        )!!

    private fun refundStatuses(paymentId: Long): List<String> =
        jdbcTemplate.queryForList(
            "select status from payment_refunds where payment_id = ? order by id",
            String::class.java,
            paymentId,
        )

    private fun paidReservation(): PaidReservation {
        val user = fixture.persistUser()
        val created = fixture.createReservation(user.id, fixture.persistOpenSlot())
        val paymentKey = "pk-audit-${created.payment.paymentId}"
        jdbcTemplate.update("update payments set payment_key = ? where id = ?", paymentKey, created.payment.paymentId)
        reservationPaymentService.handlePaymentSucceeded(created.payment.paymentReference)
        return PaidReservation(user.id, created.id, created.payment.paymentId, paymentKey)
    }

    private fun loginAsAdmin(userId: Long) {
        SecurityContextHolder.getContext().authentication =
            UsernamePasswordAuthenticationToken(
                userId.toString(),
                "",
                listOf(SimpleGrantedAuthority("ROLE_ADMIN")),
            )
    }

    private fun paymentStatus(paymentId: Long): String =
        jdbcTemplate.queryForObject("select status from payments where id = ?", String::class.java, paymentId)!!

    private fun auditDetails(
        actionCode: String,
        targetType: String,
        targetId: Long,
    ): List<String> =
        jdbcTemplate.queryForList(
            """
            select coalesce(detail, '') from admin_audit_logs
            where action_code = ? and target_type = ? and target_id = ?
            order by id
            """.trimIndent(),
            String::class.java,
            actionCode,
            targetType,
            targetId,
        )

    companion object {
        private const val OK = 200
        private const val DONE_BODY = """{"status":"DONE","totalAmount":10000,"balanceAmount":10000}"""
        private const val CANCELED_BODY =
            """{"status":"CANCELED","totalAmount":10000,"balanceAmount":0,"cancels":[{"transactionKey":"tx-retry"}]}"""
    }

    private data class PaidReservation(
        val userId: Long,
        val reservationId: Long,
        val paymentId: Long,
        val paymentKey: String,
    )
}
