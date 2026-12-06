package com.sleekydz86.idolglow.user.user.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.TossBillingService
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.UserAccountStatus
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.EnumSource
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.jdbc.core.JdbcTemplate
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.MockMvc
import org.springframework.test.web.servlet.ResultActions
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("정지·거절 회원의 이용권 멈춤")
class BlockedAccountSubscriptionPausePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var tossBillingService: TossBillingService

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(NOT_FOUND, null, null)
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } answers { approved(arg(AMOUNT_ARG)) }
    }

    @DisplayName("B1·B2·B3·B6 정지나 거절로 바꾸면 ACTIVE 구독이 PAUSED 가 되고 자동 갱신 대상에서 빠지며 다음 결제일은 그대로다")
    @ParameterizedTest
    @EnumSource(value = UserAccountStatus::class, names = ["SUSPENDED", "REJECTED"])
    fun blockingPausesActiveSubscription(blocked: UserAccountStatus) {
        // given
        val user = fixture.persistUser()
        val seeded = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        val dueBefore = dueIds()

        // when
        changeStatus(user, blocked)

        // then
        val after = subscriptionOf(user)
        assertTrue(seeded.id in dueBefore)
        assertEquals(TossBillingSubscriptionStatus.PAUSED, after.status)
        assertFalse(seeded.id in dueIds())
        assertEquals(seeded.nextBillingAt, after.nextBillingAt)
        assertEquals(1, after.cycleMonths)
        assertEquals(CREDIT, after.creditAmount)
        assertEquals("from=APPROVED to=${blocked.name} subscriptionPaused=true", lastStatusAudit(user))
    }

    @DisplayName("B4·B6 해지 예약된 구독은 정지해도 CANCEL_SCHEDULED 그대로이고 기록은 subscriptionPaused=false 다")
    @Test
    fun blockingKeepsCancelScheduled() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        tossBillingService.cancelSubscription(user.id)

        // when
        changeStatus(user, UserAccountStatus.SUSPENDED)

        // then
        assertEquals(TossBillingSubscriptionStatus.CANCEL_SCHEDULED, subscriptionOf(user).status)
        assertEquals("from=APPROVED to=SUSPENDED subscriptionPaused=false", lastStatusAudit(user))
    }

    @DisplayName("B5 정지를 풀어도 구독은 PAUSED 그대로이고 자동 갱신 대상이 아니다")
    @Test
    fun releaseDoesNotResume() {
        // given
        val user = fixture.persistUser()
        val seeded = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        changeStatus(user, UserAccountStatus.SUSPENDED)

        // when
        changeStatus(user, UserAccountStatus.APPROVED)

        // then
        assertEquals(TossBillingSubscriptionStatus.PAUSED, subscriptionOf(user).status)
        assertFalse(seeded.id in dueIds())
        assertEquals("from=SUSPENDED to=APPROVED", lastStatusAudit(user))
    }

    @DisplayName("B7 정지 회원의 실패 회차를 관리자가 다시 결제하면 409 ADMIN_BILLING_TARGET_ACCOUNT_BLOCKED 이고 토스 호출이 없다")
    @Test
    fun adminRetryForSuspendedMemberIsConflict() {
        // given
        val user = fixture.persistUser()
        val seeded = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = failedCharge(user, seeded)
        suspend(user)
        val body = """{"methodId":${seeded.billingMethod.id},"reason":"다시 결제"}"""

        // when
        val response = adminPost("$BASE/${seeded.id}/charges/$chargeId/retry", body)

        // then
        response.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value(BLOCKED_CODE))
        verifyCharged(0)
        assertEquals(TossBillingChargeStatus.FAILED, chargeRepository.findById(chargeId).orElseThrow().status)
    }

    @DisplayName("B7 정지 회원의 해지 예약을 관리자가 취소하면 409 ADMIN_BILLING_TARGET_ACCOUNT_BLOCKED 이고 구독은 해지 예약 그대로다")
    @Test
    fun adminWithdrawCancelForSuspendedMemberIsConflict() {
        // given
        val user = fixture.persistUser()
        val seeded = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        tossBillingService.cancelSubscription(user.id)
        suspend(user)

        // when
        val response = adminPost("$BASE/${seeded.id}/withdraw-cancel", """{"reason":"철회"}""")

        // then
        response.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value(BLOCKED_CODE))
        assertEquals(TossBillingSubscriptionStatus.CANCEL_SCHEDULED, subscriptionOf(user).status)
    }

    @DisplayName("B7 정지 회원의 이용권을 관리자가 바꾸면 409 ADMIN_BILLING_TARGET_ACCOUNT_BLOCKED 이고 토스 호출이 없으며 주기가 그대로다")
    @Test
    fun adminPlanChangeForSuspendedMemberIsConflict() {
        // given
        val user = fixture.persistUser()
        val seeded = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        suspend(user)
        val body = """{"cycleMonths":12,"expectedCardAmount":1,"expectedCreditAdded":0,"reason":"변경"}"""

        // when
        val response = adminPost("$BASE/${seeded.id}/plan-change", body)

        // then
        response.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value(BLOCKED_CODE))
        verifyCharged(0)
        assertEquals(1, subscriptionOf(user).cycleMonths)
    }

    private fun changeStatus(
        user: User,
        next: UserAccountStatus,
    ) {
        mockMvc
            .perform(
                patch("/admin/users/${user.id}/status")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content("""{"accountStatus":"${next.name}"}""")
                    .header(HttpHeaders.AUTHORIZATION, adminBearer()),
            ).andExpect(status().isOk)
    }

    private fun adminBearer(): String =
        "Bearer ${jwtProvider.generateToken(fixture.persistUser().id, UserRole.ADMIN).accessToken}"

    private fun adminPost(
        path: String,
        body: String,
    ): ResultActions =
        mockMvc.perform(
            post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .header(HttpHeaders.AUTHORIZATION, adminBearer()),
        )

    private fun subscribe(
        owner: User,
        status: TossBillingSubscriptionStatus,
    ): TossBillingSubscription {
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = owner.id,
                    customerKey = "idolglow-user-${owner.id}",
                    billingKey = "bk-${owner.id}",
                    isDefault = true,
                ),
            )
        return subscriptionRepository.save(
            TossBillingSubscription(
                userId = owner.id,
                billingMethod = method,
                orderName = "시험 이용권",
                amount = SUBSCRIPTION_AMOUNT,
                status = status,
                cycleMonths = 1,
                nextBillingAt = NEXT_BILLING_AT,
                lastChargedAt = NEXT_BILLING_AT.minusMonths(1),
                creditAmount = CREDIT,
            ),
        )
    }

    private fun failedCharge(
        owner: User,
        subscription: TossBillingSubscription,
    ): Long {
        val charge =
            TossBillingCharge(
                userId = owner.id,
                subscriptionId = subscription.id,
                billingMethod = subscription.billingMethod,
                orderId = "sub-${owner.id}-${UUID.randomUUID()}",
                orderName = "시험 이용권",
                amount = SUBSCRIPTION_AMOUNT,
            ).also { it.markFailed("카드 거절", null) }
        return chargeRepository.save(charge).id
    }

    private fun dueIds(): List<Long> =
        subscriptionRepository.findDueSubscriptionIds(TossBillingSubscriptionStatus.ACTIVE, NEXT_BILLING_AT.plusDays(1))

    private fun subscriptionOf(user: User): TossBillingSubscription =
        subscriptionRepository.findAll().single { it.userId == user.id }

    private fun lastStatusAudit(user: User): String =
        jdbcTemplate.queryForObject(
            "select detail from admin_audit_logs where action_code = 'USER_STATUS_UPDATE' and target_id = ? " +
                "order by id desc limit 1",
            String::class.java,
            user.id,
        )!!

    private fun suspend(user: User) {
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", user.id)
    }

    private fun verifyCharged(times: Int) {
        verify(exactly = times) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    private fun approved(amount: Long): TossApiResponse {
        val body = """{"paymentKey":"pk-${UUID.randomUUID()}","status":"DONE","totalAmount":$amount}"""
        return TossApiResponse(OK, objectMapper.readTree(body), body)
    }

    companion object {
        private const val BASE = "/admin/billing/subscriptions"
        private const val BLOCKED_CODE = "ADMIN_BILLING_TARGET_ACCOUNT_BLOCKED"
        private const val SUBSCRIPTION_AMOUNT = 4_900L
        private const val CREDIT = 700L
        private const val OK = 200
        private const val NOT_FOUND = 404
        private const val AMOUNT_ARG = 2
        private val NEXT_BILLING_AT: LocalDateTime = LocalDateTime.of(2027, 3, 15, 9, 0)
    }
}
