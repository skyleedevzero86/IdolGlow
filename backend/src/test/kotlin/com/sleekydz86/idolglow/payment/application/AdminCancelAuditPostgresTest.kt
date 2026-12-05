package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.payment.domain.PaymentStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.productpackage.admin.application.AdminReservationService
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCancelFacade
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import io.mockk.every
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

    private data class PaidReservation(
        val userId: Long,
        val reservationId: Long,
        val paymentId: Long,
        val paymentKey: String,
    )
}
