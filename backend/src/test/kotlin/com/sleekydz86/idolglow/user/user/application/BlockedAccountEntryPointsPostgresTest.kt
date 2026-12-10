package com.sleekydz86.idolglow.user.user.application

import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.payment.application.BillingPlanChangeService
import com.sleekydz86.idolglow.payment.application.PlanChangeCommand
import com.sleekydz86.idolglow.payment.application.TossBillingService
import com.sleekydz86.idolglow.payment.application.dto.IssueTossBillingKeyRequest
import com.sleekydz86.idolglow.payment.application.dto.RetryTossBillingChargeRequest
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.review.application.ProductReviewCommandService
import com.sleekydz86.idolglow.review.application.dto.CreateProductReviewCommand
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import java.time.LocalDateTime

@DisplayName("막힌 계정이 결제와 리뷰 쓰기로 가는 나머지 길 막기")
class BlockedAccountEntryPointsPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var tossBillingService: TossBillingService

    @Autowired private lateinit var planChangeService: BillingPlanChangeService

    @Autowired private lateinit var reviewCommandService: ProductReviewCommandService

    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
    }

    @DisplayName("L5 방문이 끝난 예약이 있는 회원이 탈퇴한 뒤 리뷰를 새로 쓰면 거절되고 리뷰 수가 늘지 않는다")
    @Test
    fun withdrawnMemberCannotCreateReview() {
        // given
        val slot = fixture.persistOpenSlot()
        val user = fixture.persistUser()
        val reservation = fixture.createReservation(user.id, slot)
        jdbcTemplate.update(
            "update reservations set status = 'BOOKED', visit_date = current_date - 2 where id = ?",
            reservation.id,
        )
        userWithdrawalService.withdraw(user.id)
        val command = CreateProductReviewCommand(slot.productId, user.id, reservation.id, 5, "남은 토큰으로 쓰는 리뷰 본문입니다")

        // when
        val thrown = assertThrows(CustomException::class.java) { reviewCommandService.createReview(command) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(0, number("select review_count from products where id = ?", slot.productId))
        assertEquals(0, number("select count(*) from product_reviews where product_id = ?", slot.productId))
    }

    @DisplayName("L6 일시 정지된 구독이 있는 탈퇴 계정의 카드 등록은 거절되고 구독은 일시 정지 그대로다")
    @Test
    fun withdrawnMemberCannotResumeByCardRegistration() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.PAUSED)
        userWithdrawalService.withdraw(user.id)
        val request = IssueTossBillingKeyRequest(authKey = "auth-${user.id}", customerKey = "idolglow-user-${user.id}")

        // when
        val thrown = assertThrows(CustomException::class.java) { tossBillingService.issueBillingKey(user.id, request) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals("PAUSED", subscriptionStatus(user))
    }

    @DisplayName("L7 정지된 계정이 해지 예약을 취소하려 하면 403 ACCOUNT_SUSPENDED 이고 구독은 해지 예약 그대로다")
    @Test
    fun suspendedMemberCannotWithdrawCancel() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        tossBillingService.cancelSubscription(user.id)
        suspend(user)

        // when
        val response =
            mockMvc.perform(
                post("/payments/toss/billing/subscriptions/withdraw-cancel")
                    .header(HttpHeaders.AUTHORIZATION, bearer(user)),
            )

        // then
        response.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("ACCOUNT_SUSPENDED"))
        assertEquals("CANCEL_SCHEDULED", subscriptionStatus(user))
    }

    @DisplayName("L8 정지된 계정의 실패 회차 다시 결제는 ACCOUNT_SUSPENDED 로 거절된다")
    @Test
    fun suspendedMemberCannotRetryCharge() {
        // given
        val user = fixture.persistUser()
        suspend(user)
        val request = RetryTossBillingChargeRequest(methodId = MISSING_ID)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                tossBillingService.retryFailedCharge(user.id, MISSING_ID, request)
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_SUSPENDED, thrown.getExceptionType())
    }

    @DisplayName("L9 정지된 계정의 이용권 변경은 ACCOUNT_SUSPENDED 로 거절되고 결제 주기가 그대로다")
    @Test
    fun suspendedMemberCannotChangePlan() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        suspend(user)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                planChangeService.change(user.id, PlanChangeCommand(YEARLY_MONTHS, 0, 0))
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_SUSPENDED, thrown.getExceptionType())
        assertEquals(1, number("select cycle_months from toss_billing_subscriptions where user_id = ?", user.id))
    }

    @DisplayName("L2 탈퇴 전에 받은 토큰으로 정기결제 시작 REST 를 부르면 403 ACCOUNT_WITHDRAWN 이고 구독이 생기지 않는다")
    @Test
    fun leftoverTokenStartSubscriptionIsForbidden() {
        // given
        val user = fixture.persistUser()
        val token = bearer(user)
        userWithdrawalService.withdraw(user.id)

        // when
        val response =
            mockMvc.perform(
                post("/payments/toss/billing/subscriptions/start")
                    .header(HttpHeaders.AUTHORIZATION, token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(START_BODY),
            )

        // then
        response.andExpect(status().isForbidden).andExpect(jsonPath("$.errorCode").value("ACCOUNT_WITHDRAWN"))
        assertEquals(0, number("select count(*) from toss_billing_subscriptions where user_id = ?", user.id))
    }

    private fun subscribe(
        owner: User,
        status: TossBillingSubscriptionStatus,
    ) {
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = owner.id,
                    customerKey = "idolglow-user-${owner.id}",
                    billingKey = "bk-${owner.id}",
                    isDefault = true,
                ),
            )
        subscriptionRepository.save(
            TossBillingSubscription(
                userId = owner.id,
                billingMethod = method,
                orderName = "시험 이용권",
                amount = SUBSCRIPTION_AMOUNT,
                status = status,
                cycleMonths = 1,
                nextBillingAt = LocalDateTime.now().plusDays(DAYS_LEFT),
            ),
        )
    }

    private fun suspend(user: User) {
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", user.id)
    }

    private fun bearer(user: User): String = "Bearer ${jwtProvider.generateToken(user.id, user.role).accessToken}"

    private fun subscriptionStatus(user: User): String =
        jdbcTemplate.queryForObject(
            "select status from toss_billing_subscriptions where user_id = ?",
            String::class.java,
            user.id,
        )!!

    private fun number(
        sql: String,
        id: Long,
    ): Int = jdbcTemplate.queryForObject(sql, Int::class.java, id)!!

    companion object {
        private const val SUBSCRIPTION_AMOUNT = 9900L
        private const val START_BODY =
            """{"orderName":"시험 이용권","chargeImmediately":true,"cycleMonths":1,"autoRenew":true}"""
        private const val DAYS_LEFT = 10L
        private const val YEARLY_MONTHS = 12
        private const val MISSING_ID = 999_999_999L
    }
}
