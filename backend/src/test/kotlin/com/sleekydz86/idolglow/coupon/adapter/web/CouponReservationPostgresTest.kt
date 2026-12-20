package com.sleekydz86.idolglow.coupon.adapter.web

import com.sleekydz86.idolglow.coupon.application.CouponAdminService
import com.sleekydz86.idolglow.coupon.application.CouponIssueService
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.productpackage.reservation.application.ReservationCommandService
import com.sleekydz86.idolglow.productpackage.reservation.application.dto.CreateReservationCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.math.BigDecimal
import java.util.concurrent.Callable
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

@DisplayName("예약에 쿠폰 적용")
class CouponReservationPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var couponIssueService: CouponIssueService

    @Autowired private lateinit var couponAdminService: CouponAdminService

    @Autowired private lateinit var reservationCommandService: ReservationCommandService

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

    @DisplayName("3천원 정액 쿠폰으로 1만원 상품을 7천원에 예약하면 금액 스냅샷과 결제 금액이 맞고 쿠폰은 RESERVED 다")
    @Test
    fun reservationStoresSnapshot() {
        // given
        val slot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val userCoupon = claim(seed.discountCoupon(), member)

        // when
        val result = reserve(member, slot, "7000.00", userCoupon)

        // then
        result
            .andExpect(status().isCreated)
            .andExpect(jsonPath("$.couponDiscount").value(3000.0))
            .andExpect(jsonPath("$.payment.amount").value(7000.0))
        val row =
            jdbcTemplate.queryForMap(
                "select r.id, r.order_amount, r.coupon_discount, r.total_price, r.list_price, r.user_coupon_id, " +
                    "r.coupon_snapshot_json, p.id as payment_id, p.amount from reservations r " +
                    "join payments p on p.reservation_id = r.id where r.reservation_slot_id = ?",
                slot.slotId,
            )
        assertEquals(BigDecimal("10000.00"), row["order_amount"])
        assertEquals(BigDecimal("3000.00"), row["coupon_discount"])
        assertEquals(BigDecimal("7000.00"), row["total_price"])
        assertEquals(BigDecimal("10000.00"), row["list_price"])
        assertEquals(BigDecimal("7000.00"), row["amount"])
        assertEquals(userCoupon, (row["user_coupon_id"] as Number).toLong())
        assertTrue((row["coupon_snapshot_json"] as String).contains("\"discount\":3000"))
        val bound =
            jdbcTemplate.queryForMap(
                "select status, reservation_id, payment_id from user_coupons where id = ?",
                userCoupon,
            )
        assertEquals("RESERVED", bound["status"])
        assertEquals(row["id"], bound["reservation_id"])
        assertEquals(row["payment_id"], bound["payment_id"])
        assertEquals(1, seed.count("select count(*) from coupon_histories where event_type = 'RESERVED'"))
    }

    @DisplayName("내 결제 목록은 쿠폰 예약의 주문 금액과 쿠폰 할인액을 주고 쿠폰 없는 결제의 할인액은 0 이다")
    @Test
    fun myPaymentsShowCouponDiscount() {
        // given
        val member = fixture.persistUser().id
        val couponSlot = fixture.persistOpenSlot()
        val plainSlot = fixture.persistOpenSlot()
        reserve(member, couponSlot, "7000.00", claim(seed.discountCoupon(), member)).andExpect(status().isCreated)
        mockMvc
            .perform(
                withAuth(post("/products/${plainSlot.productId}/reservations"), member)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("{\"reservationSlotId\":${plainSlot.slotId},\"totalPrice\":10000.00}"),
            ).andExpect(status().isCreated)

        // when
        val result = mockMvc.perform(withAuth(get("/mypage/payments"), member))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$[?(@.productId == ${couponSlot.productId})].orderAmount").value(10000.0))
            .andExpect(jsonPath("$[?(@.productId == ${couponSlot.productId})].couponDiscount").value(3000.0))
            .andExpect(jsonPath("$[?(@.productId == ${couponSlot.productId})].amount").value(7000.0))
            .andExpect(jsonPath("$[?(@.productId == ${plainSlot.productId})].orderAmount").value(10000.0))
            .andExpect(jsonPath("$[?(@.productId == ${plainSlot.productId})].couponDiscount").value(0.0))
    }

    @DisplayName("쿠폰을 고르고 할인 전 금액을 보내면 400 이고 예약은 없고 쿠폰은 AVAILABLE 그대로다")
    @Test
    fun mismatchedAmountRollsBack() {
        // given
        val slot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val userCoupon = claim(seed.discountCoupon(), member)

        // when
        val result = reserve(member, slot, "10000.00", userCoupon)

        // then
        result.andExpect(status().isBadRequest)
        assertEquals(0, seed.count("select count(*) from reservations where reservation_slot_id = ?", slot.slotId))
        assertEquals("AVAILABLE", statusOf(userCoupon))
    }

    @DisplayName("남의 쿠폰으로 예약하면 403 COUPON_NOT_OWNED 이다")
    @Test
    fun otherMembersCoupon() {
        // given
        val slot = fixture.persistOpenSlot()
        val owner = fixture.persistUser().id
        val other = fixture.persistUser().id
        val userCoupon = claim(seed.discountCoupon(), owner)

        // when
        val result = reserve(other, slot, "7000.00", userCoupon)

        // then
        result.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_OWNED"))
        assertEquals("AVAILABLE", statusOf(userCoupon))
    }

    @DisplayName("적용 상품이 아니면 COUPON_NOT_APPLICABLE, 최소 주문 금액 미만이면 COUPON_MIN_ORDER 이다")
    @Test
    fun scopeAndMinimum() {
        // given
        val slot = fixture.persistOpenSlot()
        val elsewhere = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val selected = claim(seed.discountCoupon(products = listOf(elsewhere.productId)), member)
        val minimum = claim(seed.discountCoupon(minOrder = 10001), member)

        // when
        val notApplicable = reserve(member, slot, "7000.00", selected)
        val belowMinimum = reserve(member, slot, "7000.00", minimum)

        // then
        notApplicable.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COUPON_NOT_APPLICABLE"))
        belowMinimum.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COUPON_MIN_ORDER"))
    }

    @DisplayName("결제 금액이 0원이 되는 쿠폰은 COUPON_AMOUNT_TOO_LOW 이고 1원이 남으면 예약된다")
    @Test
    fun minimumPaymentBoundary() {
        // given
        val zeroSlot = fixture.persistOpenSlot()
        val oneSlot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val full = claim(seed.discountCoupon(value = 10000), member)
        val almost = claim(seed.discountCoupon(value = 9999), member)

        // when
        val zero = reserve(member, zeroSlot, "1.00", full)
        val one = reserve(member, oneSlot, "1.00", almost)

        // then
        zero.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("COUPON_AMOUNT_TOO_LOW"))
        assertEquals(0, seed.count("select count(*) from reservations where reservation_slot_id = ?", zeroSlot.slotId))
        assertEquals("AVAILABLE", statusOf(full))
        one.andExpect(status().isCreated).andExpect(jsonPath("$.payment.amount").value(1.0))
    }

    @DisplayName("정률 쿠폰 미리 보기는 할인액과 결제 금액을 주고 쓸 수 없는 쿠폰은 사유를 주며 상태를 바꾸지 않는다")
    @Test
    fun previewChangesNothing() {
        // given
        val slot = fixture.persistOpenSlot(BigDecimal("12345"))
        val member = fixture.persistUser().id
        claim(seed.discountCoupon(type = "PERCENT", value = 15, max = 1500), member)
        claim(seed.discountCoupon(minOrder = 20000), member)
        val historiesBefore = seed.count("select count(*) from coupon_histories")

        // when
        val result = mockMvc.perform(withAuth(get("/products/${slot.productId}/reservations/coupon-preview"), member))

        // then
        result
            .andExpect(status().isOk)
            .andExpect(jsonPath("$.orderAmount").value(12345))
            .andExpect(jsonPath("$.items[0].usable").value(true))
            .andExpect(jsonPath("$.items[0].discount").value(1500))
            .andExpect(jsonPath("$.items[0].payAmount").value(10845))
            .andExpect(jsonPath("$.items[1].usable").value(false))
            .andExpect(jsonPath("$.items[1].reason").value("COUPON_MIN_ORDER"))
        assertEquals(historiesBefore, seed.count("select count(*) from coupon_histories"))
        assertEquals(2, seed.count("select count(*) from user_coupons where status = 'AVAILABLE'"))
    }

    @DisplayName("결제 전 예약을 회원이 취소하면 쿠폰이 AVAILABLE 로 돌아오고 RELEASED 이력이 남는다")
    @Test
    fun cancelBeforePaymentReleases() {
        // given
        val slot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val userCoupon = claim(seed.discountCoupon(), member)
        reserve(member, slot, "7000.00", userCoupon).andExpect(status().isCreated)
        val reservation = seed.count("select id from reservations where reservation_slot_id = ?", slot.slotId).toLong()

        // when
        reservationCommandService.cancelReservationByUser(reservation, member)

        // then
        assertEquals("AVAILABLE", statusOf(userCoupon))
        assertEquals(
            0,
            seed.count("select count(*) from user_coupons where id = ? and reservation_id is not null", userCoupon),
        )
        assertEquals(1, seed.count("select count(*) from coupon_histories where event_type = 'RELEASED'"))
    }

    @DisplayName("같은 쿠폰으로 서로 다른 상품을 동시에 예약하면 한 건만 되고 다른 건은 COUPON_IN_USE 이다")
    @Test
    fun sameCouponTwoReservationsConcurrently() {
        // given
        val first = fixture.persistOpenSlot()
        val second = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val userCoupon = claim(seed.discountCoupon(), member)

        // when
        val outcomes = race(listOf({ command(member, first, userCoupon) }, { command(member, second, userCoupon) }))

        // then
        assertEquals(listOf("COUPON_IN_USE", "OK"), outcomes.sorted())
        assertEquals(1, seed.count("select count(*) from reservations where user_coupon_id = ?", userCoupon))
        assertEquals("RESERVED", statusOf(userCoupon))
    }

    @DisplayName("회수와 예약이 동시에 오면 한쪽만 성공한다")
    @Test
    fun revokeRacesReservation() {
        // given
        val slot = fixture.persistOpenSlot()
        val member = fixture.persistUser().id
        val admin = seed.user(role = "ADMIN")
        val userCoupon = claim(seed.discountCoupon(), member)

        // when
        val outcomes =
            race(
                listOf(
                    { command(member, slot, userCoupon) },
                    { couponAdminService.revoke(userCoupon, admin, "경합 시험") },
                ),
            )

        // then
        assertEquals(1, outcomes.count { it == "OK" })
        val reserved = seed.count("select count(*) from reservations where user_coupon_id = ?", userCoupon)
        val expected = if (reserved == 1) "RESERVED" else "REVOKED"
        assertEquals(expected, statusOf(userCoupon))
    }

    private fun command(
        member: Long,
        slot: PostgresReservationFixture.OpenSlot,
        userCoupon: Long,
    ) = reservationCommandService.createReservation(
        CreateReservationCommand(
            productId = slot.productId,
            reservationSlotId = slot.slotId,
            userId = member,
            totalPrice = BigDecimal("7000.00"),
            userCouponId = userCoupon,
        ),
    )

    private fun race(actions: List<() -> Any>): List<String> {
        val pool = Executors.newFixedThreadPool(actions.size)
        val start = CountDownLatch(1)
        val futures =
            actions.map { action ->
                pool.submit(
                    Callable {
                        start.await()
                        try {
                            action()
                            "OK"
                        } catch (error: CustomException) {
                            error.getExceptionType().errorCode
                        }
                    },
                )
            }
        start.countDown()
        val outcomes = futures.map { it.get(WAIT_SECONDS, TimeUnit.SECONDS) }
        pool.shutdown()
        return outcomes
    }

    private fun claim(
        coupon: Long,
        member: Long,
    ): Long = couponIssueService.claim(coupon, member).id

    private fun statusOf(userCoupon: Long): String =
        jdbcTemplate.queryForObject("select status from user_coupons where id = ?", String::class.java, userCoupon)!!

    private fun reserve(
        member: Long,
        slot: PostgresReservationFixture.OpenSlot,
        totalPrice: String,
        userCoupon: Long,
    ): ResultActions =
        mockMvc.perform(
            withAuth(post("/products/${slot.productId}/reservations"), member)
                .contentType(MediaType.APPLICATION_JSON)
                .content(
                    "{\"reservationSlotId\":${slot.slotId},\"totalPrice\":$totalPrice,\"userCouponId\":$userCoupon}",
                ),
        )

    private fun withAuth(
        request: org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder,
        member: Long,
    ) = request.header(
        HttpHeaders.AUTHORIZATION,
        "Bearer ${jwtProvider.generateToken(member, UserRole.USER).accessToken}",
    )

    companion object {
        private const val WAIT_SECONDS = 30L
    }
}
