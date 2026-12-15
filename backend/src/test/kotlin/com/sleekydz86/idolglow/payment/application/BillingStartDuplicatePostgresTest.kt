package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.adapter.security.JwtProvider
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingStartExceptionType
import com.sleekydz86.idolglow.payment.application.dto.StartTossBillingSubscriptionRequest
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
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.domain.vo.UserRole
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post
import org.springframework.test.web.servlet.result.MockMvcResultMatchers.status
import org.springframework.test.web.servlet.setup.DefaultMockMvcBuilder
import org.springframework.test.web.servlet.setup.MockMvcBuilders
import org.springframework.web.context.WebApplicationContext
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@DisplayName("구독 시작 중복 결제 방지 PostgreSQL")
class BillingStartDuplicatePostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var tossBillingService: TossBillingService

    @Autowired
    private lateinit var executor: BillingChargeExecutor

    @Autowired
    private lateinit var membershipQuery: GlowPassMembershipQuery

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired
    private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired
    private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired
    private lateinit var context: WebApplicationContext

    @Autowired
    private lateinit var jwtProvider: JwtProvider

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()

    @BeforeEach
    fun setUp() {
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(404, null, null)
    }

    @DisplayName("이용 중인 회원이 다른 구매 요청으로 다시 사면 409 BILLING_ALREADY_ACTIVE 이고 토스를 다시 부르지 않는다")
    @Test
    fun activeMemberCannotBuyAgain() {
        // given
        val userId = seedMember()
        stubCharge(approved())
        tossBillingService.startSubscription(userId, request())

        // when
        val error = runCatching { tossBillingService.startSubscription(userId, request()) }.exceptionOrNull()

        // then
        assertThat(errorType(error)).isEqualTo(BillingStartExceptionType.ALREADY_ACTIVE)
        assertThat(charges(userId)).hasSize(1)
        verifyCharged(1)
    }

    @DisplayName("해지 예약했지만 끝나는 날이 남은 회원이 다시 사면 409 BILLING_ALREADY_ACTIVE 이고 토스를 부르지 않는다")
    @Test
    fun cancelScheduledMemberCannotBuyAgain() {
        // given
        val userId = seedMember()
        val endsAt = LocalDateTime.now().plusDays(10)
        seedSubscription(userId, TossBillingSubscriptionStatus.CANCEL_SCHEDULED, endsAt = endsAt)

        // when
        val error = runCatching { tossBillingService.startSubscription(userId, request()) }.exceptionOrNull()

        // then
        assertThat(errorType(error)).isEqualTo(BillingStartExceptionType.ALREADY_ACTIVE)
        assertThat(subscription(userId).status).isEqualTo(TossBillingSubscriptionStatus.CANCEL_SCHEDULED)
        verifyCharged(0)
    }

    @DisplayName("같은 구매 요청을 다시 보내면 새 승인 없이 지금 구독을 돌려준다")
    @Test
    fun sameRequestIdReplaysResult() {
        // given
        val userId = seedMember()
        val same = request()
        stubCharge(approved())
        tossBillingService.startSubscription(userId, same)

        // when
        val replay = tossBillingService.startSubscription(userId, same)

        // then
        assertThat(replay.status).isEqualTo(TossBillingSubscriptionStatus.ACTIVE)
        assertThat(charges(userId)).hasSize(1)
        verifyCharged(1)
    }

    @DisplayName("승인 뒤 응답을 잃고 같은 구매 요청으로 다시 오면 주문 조회로 확정하고 다시 승인하지 않는다")
    @Test
    fun lostResponseIsConfirmedByLookup() {
        // given
        val userId = seedMember()
        val same = request()
        stubCharge(TossApiResponse(0, null, null))
        runCatching { tossBillingService.startSubscription(userId, same) }
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns approved()

        // when
        tossBillingService.startSubscription(userId, same)

        // then
        assertThat(charges(userId).single().status).isEqualTo(TossBillingChargeStatus.DONE)
        assertThat(membershipQuery.isActive(userId, LocalDateTime.now())).isTrue()
        verifyCharged(1)
    }

    @DisplayName("카드 거절 뒤 같은 구매 요청으로 다시 오면 같은 회차를 다시 결제한다")
    @Test
    fun failedSameRequestRetriesSameCharge() {
        // given
        val userId = seedMember()
        val same = request()
        stubCharge(rejected())
        runCatching { tossBillingService.startSubscription(userId, same) }
        stubCharge(approved())

        // when
        tossBillingService.startSubscription(userId, same)

        // then
        assertThat(charges(userId).single().status).isEqualTo(TossBillingChargeStatus.DONE)
        assertThat(membershipQuery.isActive(userId, LocalDateTime.now())).isTrue()
    }

    @DisplayName("카드 거절 뒤 같은 구매 요청 ID 로 다른 기간을 고르면 거절하고 예전 금액으로 다시 결제하지 않는다")
    @Test
    fun failedSameRequestWithOtherPlanIsRejected() {
        // given
        val userId = seedMember()
        val requestId = UUID.randomUUID().toString()
        stubCharge(rejected())
        runCatching { tossBillingService.startSubscription(userId, request(requestId)) }
        stubCharge(approved())

        // when
        val error =
            runCatching {
                val monthly = StartTossBillingSubscriptionRequest(cycleMonths = 1, requestId = requestId)
                tossBillingService.startSubscription(userId, monthly)
            }.exceptionOrNull()

        // then
        assertThat(error).isInstanceOf(IllegalArgumentException::class.java)
        assertThat(charges(userId).single().status).isEqualTo(TossBillingChargeStatus.FAILED)
        assertThat(subscription(userId).status).isEqualTo(TossBillingSubscriptionStatus.PAUSED)
        verifyCharged(1)
    }

    @DisplayName("결과를 기다리는 회차가 있으면 다른 구매 요청은 409 BILLING_START_IN_PROGRESS 이고 토스를 부르지 않는다")
    @Test
    fun pendingChargeRejectsOtherRequest() {
        // given
        val userId = seedMember()
        val subscriptionId = seedSubscription(userId, TossBillingSubscriptionStatus.PAUSED)
        chargeRepository.saveAndFlush(pendingCharge(userId, subscriptionId))

        // when
        val error = runCatching { tossBillingService.startSubscription(userId, request()) }.exceptionOrNull()

        // then
        assertThat(errorType(error)).isEqualTo(BillingStartExceptionType.START_IN_PROGRESS)
        assertThat(subscription(userId).status).isEqualTo(TossBillingSubscriptionStatus.PAUSED)
        verifyCharged(0)
    }

    @DisplayName("결과를 기다리는 회차가 있는 구독의 정기 결제는 새 회차를 만들지 않고 그 회차를 확정한다")
    @Test
    fun periodChargeReusesPendingCharge() {
        // given
        val userId = seedMember()
        val due = LocalDateTime.now().minusMinutes(1)
        val subscriptionId = seedSubscription(userId, TossBillingSubscriptionStatus.ACTIVE, nextBillingAt = due)
        val pending = chargeRepository.saveAndFlush(pendingCharge(userId, subscriptionId))
        stubCharge(approved())

        // when
        executor.chargeSubscription(subscriptionId)

        // then
        val after = charges(userId)
        assertThat(after).hasSize(1)
        assertThat(after.single().id).isEqualTo(pending.id)
        assertThat(after.single().status).isEqualTo(TossBillingChargeStatus.DONE)
        verifyCharged(1)
    }

    @DisplayName("시작 결제 주문번호는 시각이 아니라 구매 요청 ID 로 만든다")
    @Test
    fun startOrderIdUsesRequestId() {
        // given
        val userId = seedMember()
        val requestId = UUID.randomUUID().toString()
        stubCharge(approved())

        // when
        tossBillingService.startSubscription(userId, request(requestId))

        // then
        val subscriptionId = subscription(userId).id
        assertThat(charges(userId).single().orderId).isEqualTo("sub-$subscriptionId-s${requestId.replace("-", "")}")
    }

    @DisplayName("이미 있는 구독에 다른 구매 요청 두 개가 동시에 오면 회차는 하나만 생기고 토스도 한 번만 부른다")
    @Test
    fun concurrentRequestsOnExistingSubscriptionChargeOnce() {
        // given
        val userId = seedMember()
        seedSubscription(userId, TossBillingSubscriptionStatus.CANCELED)

        // when
        val outcomes = startConcurrently(userId)

        // then
        assertThat(outcomes.successes.get()).isEqualTo(1)
        assertThat(outcomes.rejected.get()).isEqualTo(1)
        assertThat(charges(userId)).hasSize(1)
        verifyCharged(1)
    }

    @DisplayName("구독이 없는 회원의 구매 요청 두 개가 동시에 오면 구독과 회차는 하나만 생긴다")
    @Test
    fun concurrentFirstPurchasesChargeOnce() {
        // given
        val userId = seedMember()

        // when
        val outcomes = startConcurrently(userId)

        // then
        assertThat(outcomes.successes.get()).isEqualTo(1)
        assertThat(outcomes.rejected.get()).isEqualTo(1)
        assertThat(charges(userId)).hasSize(1)
        verifyCharged(1)
    }

    @DisplayName("구매 요청 ID 가 UUID 형식이 아니면 400 이고 구독을 만들지 않으며 토스를 부르지 않는다")
    @Test
    fun malformedRequestIdIsRejected() {
        // given
        val userId = seedMember()
        val token = jwtProvider.generateToken(userId, UserRole.USER).accessToken
        val mockMvc = MockMvcBuilders.webAppContextSetup(context).apply<DefaultMockMvcBuilder>(springSecurity()).build()
        val body =
            """{"orderName":"시험 이용권","chargeImmediately":true,"cycleMonths":3,"autoRenew":true,""" +
                """"requestId":"sub-1-20261215"}"""

        // when
        val response =
            mockMvc.perform(
                post("/payments/toss/billing/subscriptions/start")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer $token")
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(body),
            )

        // then
        response.andExpect(status().isBadRequest)
        assertThat(subscriptionRepository.findByUserIdAndPlanCode(userId, TossBillingService.PLAN_MONTHLY)).isNull()
        verifyCharged(0)
    }

    private fun startConcurrently(userId: Long): Outcomes {
        val outcomes = Outcomes()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } answers {
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            approved()
        }
        val start = CountDownLatch(1)
        val threads =
            List(2) {
                Thread {
                    start.await(10, TimeUnit.SECONDS)
                    val result = runCatching { tossBillingService.startSubscription(userId, request()) }
                    outcomes.record(result.exceptionOrNull())
                }
            }
        threads.forEach(Thread::start)
        start.countDown()
        entered.await(10, TimeUnit.SECONDS)
        Thread.sleep(SETTLE_MILLIS)
        release.countDown()
        threads.forEach { it.join(20_000) }
        return outcomes
    }

    private class Outcomes {
        val successes = AtomicInteger()
        val rejected = AtomicInteger()

        fun record(error: Throwable?) {
            when {
                error == null -> successes.incrementAndGet()
                errorType(error) in REJECTIONS -> rejected.incrementAndGet()
            }
        }
    }

    private fun request(requestId: String = UUID.randomUUID().toString()) =
        StartTossBillingSubscriptionRequest(cycleMonths = 3, requestId = requestId)

    private fun subscription(userId: Long): TossBillingSubscription =
        subscriptionRepository.findByUserIdAndPlanCode(userId, TossBillingService.PLAN_MONTHLY)!!

    private fun charges(userId: Long): List<TossBillingCharge> =
        chargeRepository.findAllByUserIdOrderByIdDesc(userId).filter { it.orderId.startsWith("sub-") }

    private fun stubCharge(response: TossApiResponse) {
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } returns response
    }

    private fun verifyCharged(times: Int) {
        verify(exactly = times) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    private fun approved(): TossApiResponse {
        val raw = """{"paymentKey":"pk-${UUID.randomUUID()}","status":"DONE","totalAmount":$QUARTERLY_AMOUNT}"""
        return TossApiResponse(200, objectMapper.readTree(raw), raw)
    }

    private fun rejected(): TossApiResponse {
        val raw = """{"message":"카드사 거절"}"""
        return TossApiResponse(400, objectMapper.readTree(raw), raw)
    }

    private fun pendingCharge(
        userId: Long,
        subscriptionId: Long,
    ): TossBillingCharge =
        TossBillingCharge(
            userId = userId,
            subscriptionId = subscriptionId,
            billingMethod = defaultMethod(userId),
            orderId = "sub-$subscriptionId-pending-${UUID.randomUUID()}",
            orderName = "IdolGlow Glow Pass 3개월",
            amount = QUARTERLY_AMOUNT,
        )

    private fun seedSubscription(
        userId: Long,
        status: TossBillingSubscriptionStatus,
        endsAt: LocalDateTime? = null,
        nextBillingAt: LocalDateTime? = endsAt,
    ): Long =
        subscriptionRepository
            .saveAndFlush(
                TossBillingSubscription(
                    userId = userId,
                    billingMethod = defaultMethod(userId),
                    orderName = "IdolGlow Glow Pass 3개월",
                    amount = QUARTERLY_AMOUNT,
                    status = status,
                    nextBillingAt = nextBillingAt,
                    lastChargedAt = LocalDateTime.now().minusMonths(1),
                    endsAt = endsAt,
                    cycleMonths = 3,
                    autoRenew = status != TossBillingSubscriptionStatus.CANCEL_SCHEDULED,
                ),
            ).id

    private fun defaultMethod(userId: Long): TossBillingMethod =
        methodRepository.findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId).first()

    private fun seedMember(): Long {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = userJpaRepository.save(User(email = "sd$token@test.com", nickname = Nickname.of("s$token")))
        methodRepository.save(
            TossBillingMethod(
                userId = user.id,
                customerKey = "idolglow-user-${user.id}",
                billingKey = "bk-$token",
                isDefault = true,
            ),
        )
        return user.id
    }

    companion object {
        private const val QUARTERLY_AMOUNT = 13_900L
        private const val SETTLE_MILLIS = 1_500L
        private val REJECTIONS =
            setOf(BillingStartExceptionType.ALREADY_ACTIVE, BillingStartExceptionType.START_IN_PROGRESS)

        private fun errorType(error: Throwable?) = (error as? CustomException)?.getExceptionType()
    }
}
