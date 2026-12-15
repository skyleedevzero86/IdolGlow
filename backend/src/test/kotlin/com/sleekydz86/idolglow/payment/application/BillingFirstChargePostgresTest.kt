package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.payment.application.dto.StartTossBillingSubscriptionRequest
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.user.user.domain.User
import com.sleekydz86.idolglow.user.user.domain.vo.Nickname
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("구독 첫 결제와 혜택 PostgreSQL")
class BillingFirstChargePostgresTest : PostgresIntegrationTest() {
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

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()
    private val quarterly = StartTossBillingSubscriptionRequest(cycleMonths = 3)

    @BeforeEach
    fun setUp() {
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(404, null, null)
    }

    @DisplayName("시작 결제가 실패하면 구독은 바로 정지되고 혜택이 없다")
    @Test
    fun failedStartGivesNoBenefit() {
        // given
        val seeded = seedMember()
        stubCharge(rejected())

        // when
        runCatching { tossBillingService.startSubscription(seeded.userId, quarterly) }

        // then
        val subscription = subscription(seeded.userId)
        assertThat(subscription.status).isEqualTo(TossBillingSubscriptionStatus.PAUSED)
        assertThat(subscription.retryAt).isNull()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isFalse()
    }

    @DisplayName("시작 결제 결과를 모르면 혜택이 없다")
    @Test
    fun unknownStartGivesNoBenefit() {
        // given
        val seeded = seedMember()
        stubCharge(TossApiResponse(0, null, null))

        // when
        runCatching { tossBillingService.startSubscription(seeded.userId, quarterly) }

        // then
        assertThat(subscription(seeded.userId).awaitingFirstCharge).isTrue()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isFalse()
    }

    @DisplayName("시작 결제가 토스에서 처리되는 동안에는 혜택이 없다")
    @Test
    fun processingStartGivesNoBenefit() {
        // given
        val seeded = seedMember()
        var memberWhileCharging: Boolean? = null
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } answers {
            memberWhileCharging = membershipQuery.isActive(seeded.userId, LocalDateTime.now())
            approved(QUARTERLY_AMOUNT)
        }

        // when
        tossBillingService.startSubscription(seeded.userId, quarterly)

        // then
        assertThat(memberWhileCharging).isFalse()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
    }

    @DisplayName("시작 결제가 승인되면 첫 결제 대기를 끄고 혜택을 준다")
    @Test
    fun approvedStartGivesBenefit() {
        // given
        val seeded = seedMember()
        stubCharge(approved(QUARTERLY_AMOUNT))

        // when
        tossBillingService.startSubscription(seeded.userId, quarterly)

        // then
        val subscription = subscription(seeded.userId)
        assertThat(subscription.status).isEqualTo(TossBillingSubscriptionStatus.ACTIVE)
        assertThat(subscription.awaitingFirstCharge).isFalse()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
    }

    @DisplayName("적립금으로 0원인 시작 결제는 토스를 부르지 않고 혜택을 준다")
    @Test
    fun creditCoveredStartGivesBenefitWithoutToss() {
        // given
        val seeded = seedMember()
        seedEndedSubscription(seeded, credit = 20_000L)

        // when
        tossBillingService.startSubscription(seeded.userId, quarterly)

        // then
        val subscription = subscription(seeded.userId)
        assertThat(subscription.awaitingFirstCharge).isFalse()
        assertThat(subscription.creditAmount).isEqualTo(20_000L - QUARTERLY_AMOUNT)
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @DisplayName("한 달 뒤 첫 결제로 시작하면 첫 결제 전에는 혜택이 없고 결제가 끝나면 혜택을 준다")
    @Test
    fun deferredStartGivesBenefitOnlyAfterCharge() {
        // given
        val seeded = seedMember()
        val deferred = quarterly.copy(chargeImmediately = false)

        // when
        tossBillingService.startSubscription(seeded.userId, deferred)
        val memberBeforeCharge = membershipQuery.isActive(seeded.userId, LocalDateTime.now())
        val due = subscription(seeded.userId).nextBillingAt!!
        stubCharge(approved(QUARTERLY_AMOUNT))
        executor.chargeSubscription(subscription(seeded.userId).id, due)

        // then
        assertThat(memberBeforeCharge).isFalse()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
    }

    @DisplayName("정지된 구독을 다시 시작하면 결제 전에는 혜택이 없다")
    @Test
    fun resumedSubscriptionGivesNoBenefitBeforeCharge() {
        // given
        val seeded = seedMember()
        val paused = seedEndedSubscription(seeded, credit = 0L, status = TossBillingSubscriptionStatus.PAUSED)

        // when
        tossBillingService.resumePausedSubscription(seeded.userId, seeded.methodId)

        // then
        val subscription = subscriptionRepository.findById(paused).orElseThrow()
        assertThat(subscription.status).isEqualTo(TossBillingSubscriptionStatus.ACTIVE)
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isFalse()
    }

    @DisplayName("결제를 마친 구독의 정기 갱신이 한 번 실패하면 예전처럼 다시 시도를 기다리며 혜택을 유지한다")
    @Test
    fun renewalFailureKeepsBenefit() {
        // given
        val seeded = seedMember()
        val due = LocalDateTime.now().minusMinutes(1)
        val id = seedEndedSubscription(seeded, credit = 0L, status = TossBillingSubscriptionStatus.ACTIVE, due = due)
        stubCharge(rejected())

        // when
        runCatching { executor.chargeSubscription(id, due) }

        // then
        val subscription = subscriptionRepository.findById(id).orElseThrow()
        assertThat(subscription.status).isEqualTo(TossBillingSubscriptionStatus.ACTIVE)
        assertThat(subscription.failCount).isEqualTo(1)
        assertThat(subscription.retryAt).isNotNull()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
    }

    @DisplayName("결과를 모르던 시작 결제가 주문 조회로 승인 확인되면 혜택을 준다")
    @Test
    fun unknownStartReconciledGivesBenefit() {
        // given
        val seeded = seedMember()
        stubCharge(TossApiResponse(0, null, null))
        runCatching { tossBillingService.startSubscription(seeded.userId, quarterly) }
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns approved(QUARTERLY_AMOUNT)
        val subscription = subscription(seeded.userId)

        // when
        executor.chargeSubscription(subscription.id, subscription.nextBillingAt!!)

        // then
        assertThat(subscription(seeded.userId).awaitingFirstCharge).isFalse()
        assertThat(membershipQuery.isActive(seeded.userId, LocalDateTime.now())).isTrue()
        verify(exactly = 1) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    private fun subscription(userId: Long): TossBillingSubscription =
        subscriptionRepository.findByUserIdAndPlanCode(userId, TossBillingService.PLAN_MONTHLY)!!

    private fun stubCharge(response: TossApiResponse) {
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } returns response
    }

    private fun approved(amount: Long): TossApiResponse {
        val raw = """{"paymentKey":"pk-${UUID.randomUUID()}","status":"DONE","totalAmount":$amount}"""
        return TossApiResponse(200, objectMapper.readTree(raw), raw)
    }

    private fun rejected(): TossApiResponse {
        val raw = """{"message":"카드사 거절"}"""
        return TossApiResponse(400, objectMapper.readTree(raw), raw)
    }

    private fun seedEndedSubscription(
        seeded: Seeded,
        credit: Long,
        status: TossBillingSubscriptionStatus = TossBillingSubscriptionStatus.CANCELED,
        due: LocalDateTime? = null,
    ): Long =
        subscriptionRepository
            .saveAndFlush(
                TossBillingSubscription(
                    userId = seeded.userId,
                    billingMethod = methodRepository.findById(seeded.methodId).orElseThrow(),
                    orderName = "IdolGlow Glow Pass 3개월",
                    amount = QUARTERLY_AMOUNT,
                    status = status,
                    nextBillingAt = due,
                    lastChargedAt = LocalDateTime.now().minusMonths(3),
                    cycleMonths = 3,
                    creditAmount = credit,
                ),
            ).id

    private fun seedMember(): Seeded {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = userJpaRepository.save(User(email = "fc$token@test.com", nickname = Nickname.of("f$token")))
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = "bk-$token",
                    isDefault = true,
                ),
            )
        return Seeded(user.id, method.id)
    }

    private data class Seeded(
        val userId: Long,
        val methodId: Long,
    )

    companion object {
        private const val QUARTERLY_AMOUNT = 13_900L
    }
}
