package com.sleekydz86.idolglow.coupon.adapter.web

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.payment.application.GlowPassBenefitPolicy
import com.sleekydz86.idolglow.payment.application.PaymentRefundTxService
import com.sleekydz86.idolglow.payment.application.ReservationPaymentService
import com.sleekydz86.idolglow.payment.application.TossConfirmReconcileScheduler
import com.sleekydz86.idolglow.payment.application.TossPaymentConfirmService
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCancelFacade
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.ReservationCreatedResponse
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import io.mockk.every
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import tools.jackson.databind.ObjectMapper
import java.math.BigDecimal
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("쿠폰과 결제 결과 연동")
class CouponPaymentFlowPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var couponIssueService: CouponIssueService

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var reservationCancelFacade: ReservationCancelFacade

    @Autowired private lateinit var reservationPaymentService: ReservationPaymentService

    @Autowired private lateinit var tossPaymentConfirmService: TossPaymentConfirmService

    @Autowired private lateinit var tossConfirmReconcileScheduler: TossConfirmReconcileScheduler

    @Autowired private lateinit var paymentRefundTxService: PaymentRefundTxService

    @Autowired private lateinit var glowPassBenefitPolicy: GlowPassBenefitPolicy

    @MockkBean private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()
    private lateinit var seed: CouponSeed

    @BeforeEach
    fun setUp() {
        seed = CouponSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        glowPassBenefitPolicy.clock = Clock.systemDefaultZone()
        seed.clean()
    }

    @DisplayName("토스 승인이 거절되면 결제는 FAILED, 쿠폰은 AVAILABLE 이고 RELEASED 이력이 한 줄 남는다")
    @Test
    fun rejectedApprovalReleases() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns rejected()

        // when
        confirm(member, created)

        // then
        assertEquals("FAILED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
        assertEquals(1, history("RELEASED"))
    }

    @DisplayName("토스 응답이 없으면 결제 CONFIRMING 과 쿠폰 RESERVED 를 두고 대조에서 주문이 없으면 쿠폰을 돌려준다")
    @Test
    fun timeoutKeepsReservedUntilReconcile() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns timeout()
        confirm(member, created)
        val afterTimeout = paymentStatus(created) to couponStatus(userCoupon)
        every { tossPaymentsApiClient.getPaymentByOrderId(created.payment.orderId) } returns
            TossApiResponse(404, objectMapper.readTree("""{"code":"NOT_FOUND"}"""), """{"code":"NOT_FOUND"}""")

        // when
        tossConfirmReconcileScheduler.reconcileConfirmingPayments(LocalDateTime.now().plusMinutes(1))

        // then
        assertEquals("CONFIRMING" to "RESERVED", afterTimeout)
        assertEquals("FAILED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
    }

    @DisplayName("승인 성공 뒤 같은 성공 알림이 세 번 더 와도 쿠폰은 USED 로 한 번만 바뀌고 이력도 한 줄이다")
    @Test
    fun duplicateSuccessIsIdempotent() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns done(created)
        confirm(member, created)
        val reference = paymentReference(created)

        // when
        concurrently(3) { reservationPaymentService.handlePaymentSucceeded(reference) }

        // then
        assertEquals("SUCCEEDED", paymentStatus(created))
        assertEquals("USED", couponStatus(userCoupon))
        assertEquals(1, history("USED"))
    }

    @DisplayName("전액 환불 완료가 두 번 겹쳐 와도 쿠폰은 한 번만 AVAILABLE 로 돌아오고 RESTORED 이력은 한 줄이다")
    @Test
    fun refundRestoresOnce() {
        // given
        val (member, created, userCoupon) = paidWithCoupon()
        fixCancelTimeBeforeDeadline(created.id)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns timeout()
        reservationCancelFacade.cancelByUser(created.id, member)
        val refundId = refundIdOf(created)
        val afterRequest = couponStatus(userCoupon)

        // when
        concurrently(2) { paymentRefundTxService.completeRefund(refundId, canceled(created)) }

        // then
        assertEquals("USED", afterRequest)
        assertEquals("REFUNDED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
        assertEquals(1, history("RESTORED"))
    }

    @DisplayName("사용 기한이 지난 뒤 환불이 끝나면 쿠폰은 USED 에서 EXPIRED 로 간다")
    @Test
    fun refundAfterDeadlineExpires() {
        // given
        val (member, created, userCoupon) = paidWithCoupon()
        fixCancelTimeBeforeDeadline(created.id)
        jdbcTemplate.update("update user_coupons set expires_at = now() - interval '1 minute' where id = ?", userCoupon)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns canceled(created)

        // when
        reservationCancelFacade.cancelByUser(created.id, member)

        // then
        assertEquals("REFUNDED", paymentStatus(created))
        assertEquals("EXPIRED", couponStatus(userCoupon))
        assertEquals(
            1,
            seed.count("select count(*) from coupon_histories where event_type = 'RESTORED' and to_status = 'EXPIRED'"),
        )
    }

    @DisplayName("선점이 먼저 만료되면 승인 요청은 결제를 EXPIRED 로 끝내고 쿠폰을 돌려준다")
    @Test
    fun expiredBeforeApproval() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        jdbcTemplate.update(
            "update reservations set expires_at = now() - interval '1 second' where id = ?",
            created.id,
        )
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns done(created)

        // when
        runCatching { confirm(member, created) }

        // then
        assertEquals("EXPIRED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
        assertEquals(listOf("RESERVED", "RELEASED"), historyOrder(userCoupon))
    }

    @DisplayName("토스 승인 중에 선점이 만료되면 승인 성공은 자동 환불되고 쿠폰은 USED 를 거쳐 AVAILABLE 로 돌아온다")
    @Test
    fun expiredDuringApproval() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } answers {
            jdbcTemplate.update(
                "update reservations set expires_at = now() - interval '1 second' where id = ?",
                created.id,
            )
            done(created)
        }
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns canceled(created)

        // when
        confirm(member, created)

        // then
        assertEquals("REFUNDED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
        assertEquals(listOf("RESERVED", "USED", "RESTORED"), historyOrder(userCoupon))
    }

    @DisplayName("승인이 먼저 끝나면 선점 만료 작업은 예약을 건드리지 않고 쿠폰은 USED 그대로다")
    @Test
    fun approvalBeforeExpiry() {
        // given
        val (member, created, userCoupon) = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns done(created)
        confirm(member, created)

        // when
        reservationCommandService.expirePendingReservation(created.id, LocalDateTime.now().plusHours(1))

        // then
        assertEquals("SUCCEEDED", paymentStatus(created))
        assertEquals("USED", couponStatus(userCoupon))
        assertEquals(0, history("RELEASED"))
    }

    @DisplayName("결제 전 선점이 만료되면 쿠폰은 AVAILABLE 로 돌아온다")
    @Test
    fun holdExpiryReleases() {
        // given
        val (_, created, userCoupon) = reservedWithCoupon()

        // when
        reservationCommandService.expirePendingReservation(created.id, LocalDateTime.now().plusHours(1))

        // then
        assertEquals("EXPIRED", paymentStatus(created))
        assertEquals("AVAILABLE", couponStatus(userCoupon))
        assertEquals(1, history("RELEASED"))
    }

    private fun reservedWithCoupon(): Triple<Long, ReservationCreatedResponse, Long> {
        val slot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val userCoupon = couponIssueService.claim(seed.discountCoupon(), member).id
        val created =
            reservationCommandService.createReservation(
                CreateReservationCommand(
                    productId = slot.productId,
                    reservationSlotId = slot.slotId,
                    userId = member,
                    totalPrice = BigDecimal("7000.00"),
                    userCouponId = userCoupon,
                ),
            )
        return Triple(member, created, userCoupon)
    }

    private fun paidWithCoupon(): Triple<Long, ReservationCreatedResponse, Long> {
        val reserved = reservedWithCoupon()
        every { tossPaymentsApiClient.confirm(any(), any(), any(), any()) } returns done(reserved.second)
        confirm(reserved.first, reserved.second)
        assertEquals("USED", couponStatus(reserved.third))
        return reserved
    }

    private fun fixCancelTimeBeforeDeadline(reservationId: Long) {
        val visitDate =
            jdbcTemplate.queryForObject(
                "select visit_date from reservations where id = ?",
                LocalDate::class.java,
                reservationId,
            )!!
        val zone = ZoneId.systemDefault()
        val cancelAt = visitDate.minusDays(CANCEL_DAYS_BEFORE_VISIT).atStartOfDay(zone).toInstant()
        glowPassBenefitPolicy.clock = Clock.fixed(cancelAt, zone)
    }

    private fun confirm(
        member: Long,
        created: ReservationCreatedResponse,
    ) {
        tossPaymentConfirmService.confirm(
            member,
            "pk-${created.id}",
            created.payment.orderId,
            created.payment.amount,
            null,
            null,
        )
    }

    private fun concurrently(
        times: Int,
        action: () -> Unit,
    ) {
        val pool = Executors.newFixedThreadPool(times)
        val start = CountDownLatch(1)
        val futures =
            List(times) {
                pool.submit {
                    start.await()
                    action()
                }
            }
        start.countDown()
        futures.forEach { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()
    }

    private fun done(created: ReservationCreatedResponse): TossApiResponse {
        val body =
            "{\"paymentKey\":\"pk-${created.id}\",\"orderId\":\"${created.payment.orderId}\",\"status\":\"DONE\"," +
                "\"totalAmount\":${created.payment.amount.toPlainString()},\"approvedAt\":\"2026-12-20T10:00:00+09:00\"}"
        return TossApiResponse(200, objectMapper.readTree(body), body)
    }

    private fun canceled(created: ReservationCreatedResponse): TossApiResponse {
        val body =
            "{\"paymentKey\":\"pk-${created.id}\",\"status\":\"CANCELED\",\"balanceAmount\":0," +
                "\"totalAmount\":${created.payment.amount.toPlainString()}," +
                "\"cancels\":[{\"transactionKey\":\"tx-${created.id}\"}]}"
        return TossApiResponse(200, objectMapper.readTree(body), body)
    }

    private fun rejected(): TossApiResponse =
        TossApiResponse(400, objectMapper.readTree("""{"message":"승인 거절"}"""), """{"message":"승인 거절"}""")

    private fun timeout(): TossApiResponse =
        TossApiResponse(0, null, "Read timed out", IllegalStateException("Read timed out"))

    private fun paymentStatus(created: ReservationCreatedResponse): String =
        jdbcTemplate.queryForObject(
            "select status from payments where id = ?",
            String::class.java,
            created.payment.paymentId,
        )!!

    private fun paymentReference(created: ReservationCreatedResponse): String =
        jdbcTemplate.queryForObject(
            "select payment_reference from payments where id = ?",
            String::class.java,
            created.payment.paymentId,
        )!!

    private fun refundIdOf(created: ReservationCreatedResponse): Long =
        jdbcTemplate.queryForObject(
            "select id from payment_refunds where payment_id = ? order by id desc limit 1",
            Long::class.java,
            created.payment.paymentId,
        )!!

    private fun couponStatus(userCoupon: Long): String =
        jdbcTemplate.queryForObject("select status from user_coupons where id = ?", String::class.java, userCoupon)!!

    private fun history(event: String): Int =
        seed.count("select count(*) from coupon_histories where event_type = ?", event)

    private fun historyOrder(userCoupon: Long): List<String> =
        jdbcTemplate.queryForList(
            "select event_type from coupon_histories where user_coupon_id = ? and event_type <> 'ISSUED' order by id",
            String::class.java,
            userCoupon,
        )

    companion object {
        private const val WAIT_SECONDS = 30L
        private const val CANCEL_DAYS_BEFORE_VISIT = 5L
    }
}
