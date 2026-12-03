package com.sleekydz86.idolglow.payment.adapter.web

import com.jayway.jsonpath.JsonPath
import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.payment.application.AdminBillingControlService
import com.sleekydz86.idolglow.payment.application.BillingDefaults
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
import com.sleekydz86.idolglow.productpackage.admin.infrastructure.AdminAuditLogRepository
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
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
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("관리자 빌링 제어 API PostgreSQL")
class AdminBillingControlApiPostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var context: WebApplicationContext

    @Autowired private lateinit var jwtProvider: JwtProvider

    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var userJpaRepository: UserJpaRepository

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired private lateinit var auditRepository: AdminAuditLogRepository

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()
    private lateinit var mockMvc: MockMvc

    @BeforeEach
    fun setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(404, null, null)
    }

    @DisplayName("A1~A3 비로그인은 401, 회원은 403 이고 구독은 그대로다")
    @Test
    fun controlAdminOnly() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val path = "$BASE/${seeded.subscriptionId}/cancel"

        // when
        val anonymous = mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(reasonBody("사유")))
        val member = perform(path, reasonBody("사유"), UserRole.USER)

        // then
        anonymous.andExpect(status().isUnauthorized)
        member.andExpect(status().isForbidden)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
    }

    @DisplayName("C1·C2 사유가 없거나 공백·U+00A0 뿐이거나 200자를 넘으면 400 이고 상태는 그대로다")
    @Test
    fun rejectsInvalidReason() {
        // given
        val invalid = listOf(null, "", "   ", "  ", "가".repeat(201), "😀".repeat(201))

        // when
        val results =
            invalid.map { reason ->
                val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
                seeded to perform("$BASE/${seeded.subscriptionId}/cancel", reasonBody(reason))
            }

        // then
        results.forEach { (seeded, result) ->
            result
                .andExpect(status().isBadRequest)
                .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_REASON_INVALID"))
            assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
            assertEquals(0, auditCount(seeded))
        }
    }

    @DisplayName("C2 한글·일본어·중국어·이모지 정확히 200자 사유는 받는다")
    @Test
    fun acceptsReasonAtLimit() {
        // given
        val reasons =
            listOf("가", "あ", "中", "😀").map { it.repeat(200) } + " ${"가".repeat(200)} "

        // when
        val results =
            reasons.map { reason ->
                val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
                seeded to perform("$BASE/${seeded.subscriptionId}/cancel", reasonBody(reason))
            }

        // then
        results.forEach { (seeded, result) ->
            result.andExpect(status().isOk)
            assertEquals(TossBillingSubscriptionStatus.CANCEL_SCHEDULED, subscription(seeded).status)
            assertEquals(1, auditCount(seeded, AdminBillingControlService.ACTION_SUBSCRIPTION_CANCEL))
        }
    }

    @DisplayName("S1·S3 해지 예약은 이용 중·일시정지만 되고 해지 예약·해지 구독은 409 다")
    @Test
    fun scheduleCancelStates() {
        // given
        val allowed =
            listOf(TossBillingSubscriptionStatus.ACTIVE, TossBillingSubscriptionStatus.PAUSED)
                .map(::persistSubscription)
        val blocked =
            listOf(TossBillingSubscriptionStatus.CANCEL_SCHEDULED, TossBillingSubscriptionStatus.CANCELED)
                .map(::persistSubscription)

        // when
        val ok = allowed.map { perform("$BASE/${it.subscriptionId}/cancel", reasonBody("고객 요청")) }
        val conflict = blocked.map { perform("$BASE/${it.subscriptionId}/cancel", reasonBody("고객 요청")) }

        // then
        ok.forEach { it.andExpect(status().isOk).andExpect(jsonPath("$.resultStatus").value("CANCEL_SCHEDULED")) }
        conflict.forEach {
            it
                .andExpect(status().isConflict)
                .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_STATE_CONFLICT"))
        }
        blocked.forEach { assertEquals(0, auditCount(it)) }
    }

    @DisplayName("S2·S3 해지 철회는 종료 전 해지 예약만 되고 종료가 지났거나 이용 중이면 409 다")
    @Test
    fun withdrawCancelStates() {
        // given
        val future =
            persistSubscription(
                TossBillingSubscriptionStatus.CANCEL_SCHEDULED,
                endsAt = LocalDateTime.now().plusDays(10),
            )
        val past =
            persistSubscription(
                TossBillingSubscriptionStatus.CANCEL_SCHEDULED,
                endsAt = LocalDateTime.now().minusMinutes(1),
            )
        val active = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)

        // when
        val ok = perform("$BASE/${future.subscriptionId}/withdraw-cancel", reasonBody("철회 요청"))
        val conflicts =
            listOf(past, active).map { perform("$BASE/${it.subscriptionId}/withdraw-cancel", reasonBody("철회 요청")) }

        // then
        ok.andExpect(status().isOk).andExpect(jsonPath("$.resultStatus").value("ACTIVE"))
        assertEquals(1, auditCount(future, AdminBillingControlService.ACTION_SUBSCRIPTION_WITHDRAW))
        conflicts.forEach {
            it
                .andExpect(status().isConflict)
                .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_STATE_CONFLICT"))
        }
    }

    @DisplayName("R1·R3·R5 14일 안의 완료 회차를 관리자 사유로 환불하면 회차와 구독이 끝나고 기록이 남는다")
    @Test
    fun cancelChargeRefunds() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(seeded, approvedDaysAgo = 1)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            toss(200, """{"status":"CANCELED"}""")

        // when
        val result = perform("$BASE/${seeded.subscriptionId}/charges/$chargeId/cancel", reasonBody("이중 결제 환불"))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.resultStatus").value("CANCELED"))
        assertEquals(TossBillingChargeStatus.CANCELED, chargeRepository.findById(chargeId).orElseThrow().status)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription(seeded).status)
        assertEquals(1, auditCount(seeded, AdminBillingControlService.ACTION_CHARGE_CANCEL))
        verify(exactly = 1) { tossPaymentsApiClient.cancel(PAYMENT_KEY, "이중 결제 환불", null, any()) }
    }

    @DisplayName("D6 제어 응답에도 결제키·고객 키·빌링키가 없다")
    @Test
    fun controlResponsesHideSecrets() {
        // given
        val refunded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(refunded, approvedDaysAgo = 1)
        val scheduled = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            toss(200, """{"status":"CANCELED"}""")

        // when
        val bodies =
            listOf(
                perform("$BASE/${refunded.subscriptionId}/charges/$chargeId/cancel", reasonBody("환불")),
                perform("$BASE/${scheduled.subscriptionId}/cancel", reasonBody("해지")),
            ).map {
                it
                    .andExpect(status().isOk)
                    .andReturn()
                    .response.contentAsString
            }

        // then
        bodies.forEach { body ->
            listOf(PAYMENT_KEY, "paymentKey", "customerKey", "idolglow-user-", "billingKey", "bk-").forEach { secret ->
                assertEquals(false, body.contains(secret), "응답에 비밀 값이 있음: $secret")
            }
        }
    }

    @DisplayName("R2·R6 실패·취소 완료·취소 중·14일 지난 회차는 409 이고 토스를 부르지 않는다")
    @Test
    fun cancelChargeBlockedStates() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val failed = persistCharge(seeded, approvedDaysAgo = 1) { it.markFailed("카드 거절", null) }
        val canceled =
            persistCharge(seeded, approvedDaysAgo = 1) {
                it.markCanceling(LocalDateTime.now())
                it.markCanceled(LocalDateTime.now())
            }
        val canceling = persistCharge(seeded, approvedDaysAgo = 1) { it.markCanceling(LocalDateTime.now()) }
        val expired = persistCharge(seeded, approvedDaysAgo = 15)

        // when
        val results =
            listOf(failed, canceled, canceling, expired).map {
                perform("$BASE/${seeded.subscriptionId}/charges/$it/cancel", reasonBody("환불"))
            }

        // then
        results.forEach {
            it
                .andExpect(status().isConflict)
                .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_STATE_CONFLICT"))
        }
        assertEquals(0, auditCount(seeded))
        verify(exactly = 0) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    @DisplayName("R4·C4 토스가 환불을 거절하면 409 이고 회차는 결제 완료로 남으며 기록은 없다")
    @Test
    fun tossRejectLeavesDoneWithoutAudit() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(seeded, approvedDaysAgo = 1)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            toss(400, """{"code":"NOT_CANCELABLE_PAYMENT","message":"취소할 수 없는 결제"}""")

        // when
        val result = perform("$BASE/${seeded.subscriptionId}/charges/$chargeId/cancel", reasonBody("환불"))

        // then
        result.andExpect(status().isConflict)
        assertEquals(TossBillingChargeStatus.DONE, chargeRepository.findById(chargeId).orElseThrow().status)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
        assertEquals(0, auditCount(seeded))
    }

    @DisplayName("C6·D7 다른 구독의 회차는 404, 없는 구독은 404 다")
    @Test
    fun notFoundTargets() {
        // given
        val mine = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val others = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(others, approvedDaysAgo = 1)

        // when
        val otherCharge = perform("$BASE/${mine.subscriptionId}/charges/$chargeId/cancel", reasonBody("환불"))
        val missing = perform("$BASE/999999999/cancel", reasonBody("해지"))

        // then
        otherCharge
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_CHARGE_NOT_FOUND"))
        missing
            .andExpect(status().isNotFound)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_SUBSCRIPTION_NOT_FOUND"))
        assertEquals(TossBillingChargeStatus.DONE, chargeRepository.findById(chargeId).orElseThrow().status)
    }

    @DisplayName("G15 회원의 현재 구독이 아닌 구독은 409 다")
    @Test
    fun rejectsNonCurrentSubscription() {
        // given
        val legacy = persistSubscription(TossBillingSubscriptionStatus.ACTIVE, planCode = "LEGACY")

        // when
        val result = perform("$BASE/${legacy.subscriptionId}/cancel", reasonBody("해지"))

        // then
        result
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_NOT_CURRENT_SUBSCRIPTION"))
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(legacy).status)
    }

    @DisplayName("F1 실패 회차는 회원의 사용 가능한 카드로 다시 결제하고 기록을 남긴다")
    @Test
    fun retryFailedCharge() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = persistCharge(seeded, approvedDaysAgo = 1) { it.markFailed("카드 거절", null) }
        every { tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            toss(200, """{"status":"DONE","totalAmount":${BillingDefaults.MONTHLY_AMOUNT},"paymentKey":"pay-retry"}""")

        // when
        val result =
            perform(
                "$BASE/${seeded.subscriptionId}/charges/$chargeId/retry",
                """{"methodId":${seeded.methodId},"reason":"카드 교체 후 재결제"}""",
            )

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.resultStatus").value("DONE"))
        assertEquals(1, auditCount(seeded, AdminBillingControlService.ACTION_CHARGE_RETRY))
    }

    @DisplayName("F2 완료 회차 재결제는 409, 다른 회원 카드와 비활성 카드는 400 이다")
    @Test
    fun retryBlocked() {
        // given
        val seeded = persistSubscription(TossBillingSubscriptionStatus.ACTIVE)
        val done = persistCharge(seeded, approvedDaysAgo = 1)
        val failed = persistCharge(seeded, approvedDaysAgo = 1) { it.markFailed("카드 거절", null) }
        val otherCard = persistSubscription(TossBillingSubscriptionStatus.ACTIVE).methodId
        val inactiveCard = persistMethod(seeded.userId, active = false).id

        // when
        val doneResult = perform(retryPath(seeded, done), retryBody(seeded.methodId))
        val otherResult = perform(retryPath(seeded, failed), retryBody(otherCard))
        val inactiveResult = perform(retryPath(seeded, failed), retryBody(inactiveCard))

        // then
        doneResult
            .andExpect(status().isConflict)
            .andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_STATE_CONFLICT"))
        listOf(otherResult, inactiveResult).forEach {
            it.andExpect(status().isBadRequest).andExpect(jsonPath("$.errorCode").value("ADMIN_BILLING_METHOD_INVALID"))
        }
        assertEquals(0, auditCount(seeded))
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @DisplayName("P2·P3 이용권 변경은 미리보기 금액 그대로면 바꾸고 기록을 남긴다")
    @Test
    fun changePlanWithPreviewAmounts() {
        // given
        val seeded = persistPlanSubscription()
        val preview = adminGet("$BASE/${seeded.subscriptionId}/plan-change/preview?cycleMonths=3")
        val body =
            preview
                .andExpect(status().isOk)
                .andReturn()
                .response.contentAsString
        val cardAmount = JsonPath.read<Number>(body, "$.cardAmount").toLong()
        val creditAdded = JsonPath.read<Number>(body, "$.creditAdded").toLong()
        every { tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any()) } returns
            toss(200, """{"status":"DONE","totalAmount":$cardAmount,"paymentKey":"pay-plan"}""")

        // when
        val result = perform("$BASE/${seeded.subscriptionId}/plan-change", planBody(3, cardAmount, creditAdded))

        // then
        result.andExpect(status().isOk).andExpect(jsonPath("$.resultStatus").value("DONE"))
        assertEquals(3, subscription(seeded).cycleMonths)
        assertEquals(1, auditCount(seeded, AdminBillingControlService.ACTION_PLAN_CHANGE))
    }

    @DisplayName("P4 미리보기와 금액이 다르면 기존 이용권 변경 오류로 거절하고 기록은 없다")
    @Test
    fun changePlanAmountMismatch() {
        // given
        val seeded = persistPlanSubscription()

        // when
        val result = perform("$BASE/${seeded.subscriptionId}/plan-change", planBody(3, 1L, 1L))

        // then
        result.andExpect(status().isConflict).andExpect(jsonPath("$.errorCode").value("PLAN_CHANGE_AMOUNT_CHANGED"))
        assertEquals(6, subscription(seeded).cycleMonths)
        assertEquals(0, auditCount(seeded))
    }

    private fun retryPath(
        seeded: Seeded,
        chargeId: Long,
    ): String = "$BASE/${seeded.subscriptionId}/charges/$chargeId/retry"

    private fun retryBody(methodId: Long): String = """{"methodId":$methodId,"reason":"재결제"}"""

    private fun planBody(
        cycleMonths: Int,
        cardAmount: Long,
        creditAdded: Long,
    ): String =
        """{"cycleMonths":$cycleMonths,"expectedCardAmount":$cardAmount,""" +
            """"expectedCreditAdded":$creditAdded,"reason":"변경"}"""

    private fun reasonBody(reason: String?): String = objectMapper.writeValueAsString(mapOf("reason" to reason))

    private fun perform(
        path: String,
        body: String,
        role: UserRole = UserRole.ADMIN,
    ): ResultActions =
        mockMvc.perform(
            post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body)
                .header(HttpHeaders.AUTHORIZATION, bearer(role)),
        )

    private fun adminGet(path: String): ResultActions =
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer(UserRole.ADMIN)))

    private fun bearer(role: UserRole): String =
        "Bearer ${jwtProvider.generateToken(fixture.persistUser().id, role).accessToken}"

    private fun toss(
        status: Int,
        body: String,
    ): TossApiResponse = TossApiResponse(status, objectMapper.readTree(body), body)

    private fun auditCount(
        seeded: Seeded,
        actionCode: String? = null,
    ): Int =
        auditRepository.findAll().count {
            it.targetType == AdminBillingControlService.TARGET_TYPE &&
                it.targetId == seeded.subscriptionId &&
                (actionCode == null || it.actionCode == actionCode)
        }

    private fun subscription(seeded: Seeded): TossBillingSubscription =
        subscriptionRepository.findById(seeded.subscriptionId).orElseThrow()

    private fun persistPlanSubscription(): Seeded =
        persistSubscription(
            TossBillingSubscriptionStatus.ACTIVE,
            cycleMonths = 6,
            amount = SIX_MONTH_AMOUNT,
            lastChargedAt = LocalDateTime.now().minusDays(90),
        )

    private fun persistSubscription(
        status: TossBillingSubscriptionStatus,
        endsAt: LocalDateTime? = null,
        planCode: String = "MONTHLY",
        cycleMonths: Int = 1,
        amount: Long = BillingDefaults.MONTHLY_AMOUNT,
        lastChargedAt: LocalDateTime? = null,
    ): Seeded {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = userJpaRepository.save(User(email = "ac$token@test.com", nickname = Nickname.of("a$token")))
        val method = persistMethod(user.id, active = true)
        val subscription =
            subscriptionRepository.save(
                TossBillingSubscription(
                    userId = user.id,
                    billingMethod = method,
                    planCode = planCode,
                    orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                    amount = amount,
                    status = status,
                    nextBillingAt = LocalDateTime.now().plusDays(90),
                    lastChargedAt = lastChargedAt,
                    endsAt = endsAt,
                    cycleMonths = cycleMonths,
                ),
            )
        return Seeded(user.id, subscription.id, method.id)
    }

    private fun persistMethod(
        userId: Long,
        active: Boolean,
    ): TossBillingMethod =
        methodRepository.save(
            TossBillingMethod(
                userId = userId,
                customerKey = "idolglow-user-$userId",
                billingKey = "bk-${UUID.randomUUID()}",
                isDefault = active,
                active = active,
            ),
        )

    private fun persistCharge(
        seeded: Seeded,
        approvedDaysAgo: Long,
        change: (TossBillingCharge) -> Unit = {},
    ): Long {
        val method = methodRepository.findById(seeded.methodId).orElseThrow()
        val charge =
            TossBillingCharge(
                userId = seeded.userId,
                subscriptionId = seeded.subscriptionId,
                billingMethod = method,
                orderId = "sub-${seeded.subscriptionId}-${UUID.randomUUID()}",
                orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                amount = BillingDefaults.MONTHLY_AMOUNT,
            ).also {
                it.markDone(
                    paymentKey = PAYMENT_KEY,
                    raw = null,
                    approvedAt = LocalDateTime.now().minusDays(approvedDaysAgo),
                )
                change(it)
            }
        return chargeRepository.save(charge).id
    }

    private data class Seeded(
        val userId: Long,
        val subscriptionId: Long,
        val methodId: Long,
    )

    companion object {
        private const val BASE = "/admin/billing/subscriptions"
        private const val PAYMENT_KEY = "pay-admin-control"
        private const val SIX_MONTH_AMOUNT = 25_900L
    }
}
