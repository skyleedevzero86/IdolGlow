package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.CouponReconcileScheduler
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.micrometer.core.instrument.MeterRegistry
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.math.BigDecimal
import java.time.LocalDateTime

@DisplayName("쿠폰 대조 정기 작업과 불일치 목록")
class CouponReconcilePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var couponIssueService: CouponIssueService

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

    @Autowired private lateinit var couponReconcileScheduler: CouponReconcileScheduler

    @Autowired private lateinit var meterRegistry: MeterRegistry

    private lateinit var mockMvc: MockMvc
    private lateinit var seed: CouponSeed

    @BeforeEach
    fun setUp() {
        mockMvc =
            MockMvcBuilders
                .webAppContextSetup(context)
                .apply<DefaultMockMvcBuilder>(springSecurity())
                .build()
        seed = CouponSeed(jdbcTemplate)
        clean()
    }

    @AfterEach
    fun clean() {
        seed.clean()
    }

    @DisplayName("결제는 FAILED 인데 쿠폰이 RESERVED 로 남았으면 대조가 AVAILABLE 로 고치고 RECONCILED 이력은 한 번만 남는다")
    @Test
    fun reservedWithFailedPaymentIsReleased() {
        // given
        val (userCoupon, paymentId) = reserved()
        jdbcTemplate.update("update payments set status = 'FAILED' where id = ?", paymentId)

        // when
        val first = couponReconcileScheduler.reconcile(LATER)
        val second = couponReconcileScheduler.reconcile(LATER)

        // then
        assertEquals(1, first.reconciled)
        assertEquals(0, second.reconciled)
        assertEquals("AVAILABLE", statusOf(userCoupon))
        assertEquals(1, seed.count("select count(*) from coupon_histories where event_type = 'RECONCILED'"))
    }

    @DisplayName("결제는 SUCCEEDED 인데 쿠폰이 RESERVED 로 남았으면 대조가 USED 로 고친다")
    @Test
    fun reservedWithSucceededPaymentIsUsed() {
        // given
        val (userCoupon, paymentId) = reserved()
        jdbcTemplate.update("update payments set status = 'SUCCEEDED' where id = ?", paymentId)

        // when
        couponReconcileScheduler.reconcile(LATER)

        // then
        assertEquals("USED", statusOf(userCoupon))
    }

    @DisplayName("쿠폰 USED 인데 결제가 FAILED 면 고치지 않고 불일치로 세며 관리자 목록에 보인다")
    @Test
    fun usedWithFailedPaymentIsReportedOnly() {
        // given
        val (userCoupon, paymentId) = reserved()
        jdbcTemplate.update("update user_coupons set status = 'USED' where id = ?", userCoupon)
        jdbcTemplate.update("update payments set status = 'FAILED' where id = ?", paymentId)
        val admin = seed.user(role = "ADMIN")

        // when
        val result = couponReconcileScheduler.reconcile(LATER)
        val listed = mockMvc.perform(withAuth(get("/admin/coupons/anomalies"), admin, UserRole.ADMIN))

        // then
        assertEquals(1, result.mismatched)
        assertEquals("USED", statusOf(userCoupon))
        assertEquals(1.0, meterRegistry.get(CouponReconcileScheduler.METRIC_MISMATCH).gauge().value())
        listed
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.mismatched.length()").value(1))
            .andExpect(jsonPath("$.mismatched[0].userCouponId").value(userCoupon))
            .andExpect(jsonPath("$.mismatched[0].paymentStatus").value("FAILED"))
    }

    @DisplayName("결제는 REFUNDED 인데 쿠폰이 USED 로 남았으면 복원 누락으로 불일치에 센다")
    @Test
    fun usedWithRefundedPaymentIsReported() {
        // given
        val (userCoupon, paymentId) = reserved()
        jdbcTemplate.update("update user_coupons set status = 'USED' where id = ?", userCoupon)
        jdbcTemplate.update("update payments set status = 'REFUNDED' where id = ?", paymentId)

        // when
        val result = couponReconcileScheduler.reconcile(LATER)

        // then
        assertEquals(1, result.mismatched)
        assertEquals("USED", statusOf(userCoupon))
    }

    @DisplayName("회원이 불일치 목록을 열면 403 이다")
    @Test
    fun memberCannotSeeAnomalies() {
        // given
        val member = seed.user()

        // when
        val result = mockMvc.perform(withAuth(get("/admin/coupons/anomalies"), member, UserRole.USER))

        // then
        result.andExpect(status().isForbidden)
    }

    @DisplayName("기한이 지났거나 정의가 끝난 AVAILABLE 쿠폰은 EXPIRED 가 되고 이력이 남는다")
    @Test
    fun expiresAvailable() {
        // given
        val member = seed.user()
        val late = couponIssueService.claim(seed.discountCoupon(), member).id
        val endedCoupon = seed.discountCoupon()
        val ended = couponIssueService.claim(endedCoupon, member).id
        val fresh = couponIssueService.claim(seed.discountCoupon(), member).id
        jdbcTemplate.update("update user_coupons set expires_at = now() - interval '1 minute' where id = ?", late)
        jdbcTemplate.update("update coupons set status = 'ENDED' where id = ?", endedCoupon)

        // when
        val result = couponReconcileScheduler.reconcile(LocalDateTime.now())

        // then
        assertEquals(2, result.expired)
        assertEquals("EXPIRED", statusOf(late))
        assertEquals("EXPIRED", statusOf(ended))
        assertEquals("AVAILABLE", statusOf(fresh))
        assertEquals(2, seed.count("select count(*) from coupon_histories where event_type = 'EXPIRED'"))
    }

    @DisplayName("결제 대기 중 30분 넘게 RESERVED 인 쿠폰은 건드리지 않고 오래 걸린 사용 예약으로 센다")
    @Test
    fun staleReservedIsCountedOnly() {
        // given
        val (userCoupon, _) = reserved()
        jdbcTemplate.update(
            "update user_coupons set updated_at = now() - interval '31 minute' where id = ?",
            userCoupon,
        )

        // when
        val result = couponReconcileScheduler.reconcile(LocalDateTime.now())

        // then
        assertEquals(1, result.staleReserved)
        assertEquals("RESERVED", statusOf(userCoupon))
    }

    private fun reserved(): Pair<Long, Long> {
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
        return userCoupon to created.payment.paymentId
    }

    private fun statusOf(userCoupon: Long): String =
        jdbcTemplate.queryForObject("select status from user_coupons where id = ?", String::class.java, userCoupon)!!

    private fun withAuth(
        request: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder,
        userId: Long,
        role: UserRole,
    ) = request.header(HttpHeaders.AUTHORIZATION, "Bearer ${jwtProvider.generateToken(userId, role).accessToken}")

    companion object {
        private val LATER: LocalDateTime = LocalDateTime.now().plusMinutes(5)
    }
}
