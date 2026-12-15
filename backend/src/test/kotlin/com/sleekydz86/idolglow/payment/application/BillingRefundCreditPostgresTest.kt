package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingChargeCancelExceptionType
import com.sleekydz86.idolglow.payment.domain.BillingRefundReviewReason
import com.sleekydz86.idolglow.payment.domain.PlanChangeQuote
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingPlanChange
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingPlanChangeJpaRepository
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

@DisplayName("빌링 환불과 적립금 정합성 PostgreSQL")
class BillingRefundCreditPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var cancelService: BillingChargeCancelService

    @Autowired
    private lateinit var planChangeService: BillingPlanChangeService

    @Autowired
    private lateinit var executor: BillingChargeExecutor

    @Autowired
    private lateinit var reconcileScheduler: BillingChargeCancelReconcileScheduler

    @Autowired
    private lateinit var userJpaRepository: UserJpaRepository

    @Autowired
    private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired
    private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired
    private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired
    private lateinit var planChangeRepository: TossBillingPlanChangeJpaRepository

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()
    private val paidAt = LocalDateTime.of(2026, 11, 28, 9, 0)
    private val changedAt = LocalDateTime.of(2026, 11, 28, 10, 0)
    private val refundAt = LocalDateTime.of(2026, 11, 29, 10, 0)
    private val yearDue = LocalDateTime.of(2027, 11, 28, 9, 0)
    private val downgrade = PlanChangeCommand(cycleMonths = 3, expectedCardAmount = 0L, expectedCreditAdded = 32_971L)

    @BeforeEach
    fun setUp() {
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPayment(any()) } returns TossApiResponse(404, null, null)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(404, null, null)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns canceledResponse()
    }

    @DisplayName("하향 변경 적립금은 그 기간을 낸 회차를 원본으로 남긴다")
    @Test
    fun downgradeRecordsSourceCharge() {
        // given
        val seeded = seedYearly()

        // when
        planChangeService.change(seeded.userId, downgrade, changedAt)

        // then
        val change = planChangeRepository.findAllBySubscriptionIdOrderByIdDesc(seeded.subscriptionId).single()
        assertThat(change.creditAdded).isEqualTo(32_971L)
        assertThat(change.sourceChargeId).isEqualTo(seeded.chargeId)
    }

    @DisplayName("원본 회차를 환불하면 그 회차에서 생긴 쓰지 않은 적립금만 회수한다")
    @Test
    fun refundForfeitsCreditFromRefundedCharge() {
        // given
        val seeded = seedYearly()
        planChangeService.change(seeded.userId, downgrade, changedAt)

        // when
        cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt)

        // then
        val charge = charge(seeded.chargeId)
        assertThat(charge.status).isEqualTo(TossBillingChargeStatus.CANCELED)
        assertThat(charge.creditForfeit).isEqualTo(32_971L)
        assertThat(subscription(seeded).creditAmount).isZero()
    }

    @DisplayName("다른 회차에서 생긴 적립금은 원본 회차를 환불해도 남는다")
    @Test
    fun refundKeepsCreditFromOtherCharge() {
        // given
        val seeded = seedYearly(credit = 12_000L)
        val older = persistCharge(seeded, approvedAt = paidAt.minusMonths(3))
        recordGrant(seeded, source = older, credit = 5_000L, periodEnd = paidAt)
        recordGrant(seeded, source = seeded.chargeId, credit = 7_000L, periodEnd = yearDue)

        // when
        cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt)

        // then
        assertThat(charge(seeded.chargeId).status).isEqualTo(TossBillingChargeStatus.CANCELED)
        assertThat(charge(seeded.chargeId).creditForfeit).isEqualTo(7_000L)
        assertThat(subscription(seeded).creditAmount).isEqualTo(5_000L)
    }

    @DisplayName("원본 회차의 적립금을 쓴 뒤 환불하면 토스를 부르지 않고 정산 검토로 남긴다")
    @Test
    fun refundAfterCreditUsedNeedsReview() {
        // given
        val seeded = seedYearly()
        planChangeService.change(seeded.userId, downgrade, changedAt)
        persistCharge(seeded, approvedAt = changedAt.plusMinutes(30), creditUsed = 10_000L)
        useCredit(seeded, 10_000L)

        // when
        val error = refundError(seeded)

        // then
        assertReview(error, seeded, BillingRefundReviewReason.CREDIT_USED)
        assertThat(subscription(seeded).creditAmount).isEqualTo(22_971L)
    }

    @DisplayName("출처를 모르는 적립금이 남아 있으면 환불하지 않고 정산 검토로 남긴다")
    @Test
    fun unknownCreditNeedsReview() {
        // given
        val seeded = seedYearly(credit = 5_000L)

        // when
        val error = refundError(seeded)

        // then
        assertReview(error, seeded, BillingRefundReviewReason.CREDIT_SOURCE_UNKNOWN)
        assertThat(subscription(seeded).creditAmount).isEqualTo(5_000L)
    }

    @DisplayName("원본이 비어 있는 적립 기록이 있으면 환불하지 않고 정산 검토로 남긴다")
    @Test
    fun legacyGrantWithoutSourceNeedsReview() {
        // given
        val seeded = seedYearly(credit = 7_000L)
        recordGrant(seeded, source = null, credit = 7_000L, periodEnd = yearDue)

        // when
        val error = refundError(seeded)

        // then
        assertReview(error, seeded, BillingRefundReviewReason.CREDIT_SOURCE_UNKNOWN)
        assertThat(subscription(seeded).creditAmount).isEqualTo(7_000L)
    }

    @DisplayName("적립금을 쓴 회차를 환불하면 토스를 부르지 않고 정산 검토로 남긴다")
    @Test
    fun chargeThatUsedCreditNeedsReview() {
        // given
        val seeded = seedYearly(chargeCreditUsed = 20_971L)

        // when
        val error = refundError(seeded)

        // then
        assertReview(error, seeded, BillingRefundReviewReason.CHARGE_USED_CREDIT)
    }

    @DisplayName("이용권 변경 차액 회차를 환불하면 토스를 부르지 않고 정산 검토로 남긴다")
    @Test
    fun planChangeChargeNeedsReview() {
        // given
        val seeded = seedYearly()
        val diff = persistCharge(seeded, approvedAt = changedAt, subscriptionLinked = false)
        recordGrant(seeded, source = seeded.chargeId, credit = 0L, periodEnd = yearDue, chargeId = diff)

        // when
        val error = runCatching { cancelService.cancel(seeded.userId, diff, null, refundAt) }.exceptionOrNull()

        // then
        assertThat((error as? CustomException)?.getExceptionType())
            .isEqualTo(BillingChargeCancelExceptionType.REFUND_REVIEW_REQUIRED)
        assertThat(charge(diff).status).isEqualTo(TossBillingChargeStatus.DONE)
        assertThat(charge(diff).refundReviewReason).isEqualTo(BillingRefundReviewReason.PLAN_CHANGE_CHARGE)
        verify(exactly = 0) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    @DisplayName("같은 구독에 결과를 기다리는 회차가 있으면 환불을 거절하고 토스를 부르지 않는다")
    @Test
    fun pendingChargeBlocksRefund() {
        // given
        val seeded = seedYearly()
        chargeRepository.saveAndFlush(newCharge(seeded, "pend-${seeded.subscriptionId}", subscriptionLinked = true))

        // when
        val error = refundError(seeded)

        // then
        assertThat((error as? CustomException)?.getExceptionType())
            .isEqualTo(BillingChargeCancelExceptionType.CHARGE_IN_PROGRESS)
        assertThat(charge(seeded.chargeId).status).isEqualTo(TossBillingChargeStatus.DONE)
        verify(exactly = 0) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    @DisplayName("취소 중 회차가 있으면 정기결제는 새 회차를 만들지 않고 적립금을 쓰지 않는다")
    @Test
    fun cancelingBlocksNewPeriodCharge() {
        // given
        val seeded = seedYearly(credit = 5_000L, nextBillingAt = refundAt)
        val charge = charge(seeded.chargeId)
        charge.markCanceling(refundAt)
        chargeRepository.saveAndFlush(charge)

        // when
        val result = runCatching { executor.chargeSubscription(seeded.subscriptionId, refundAt) }

        // then
        assertThat(result.isFailure).isTrue()
        assertThat(chargeRepository.findAllBySubscriptionIdOrderByIdDesc(seeded.subscriptionId)).hasSize(1)
        assertThat(subscription(seeded).creditAmount).isEqualTo(5_000L)
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @DisplayName("토스 취소 결과를 모르면 회수하지 않고 대사가 취소를 확인한 뒤 한 번만 회수한다")
    @Test
    fun unknownResultForfeitsOnceAfterReconcile() {
        // given
        val seeded = seedYearly(credit = 12_000L)
        val older = persistCharge(seeded, approvedAt = paidAt.minusMonths(3))
        recordGrant(seeded, source = older, credit = 5_000L, periodEnd = paidAt)
        recordGrant(seeded, source = seeded.chargeId, credit = 7_000L, periodEnd = yearDue)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns TossApiResponse(0, null, null)
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns tossResponse(200, """{"status":"CANCELED"}""")

        // when
        runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt) }
        val beforeReconcile = subscription(seeded).creditAmount
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(6))

        // then
        assertThat(beforeReconcile).isEqualTo(12_000L)
        assertThat(charge(seeded.chargeId).status).isEqualTo(TossBillingChargeStatus.CANCELED)
        assertThat(subscription(seeded).creditAmount).isEqualTo(5_000L)
    }

    @DisplayName("토스가 취소를 거절하면 적립금을 회수하지 않고 회수 예정 금액도 지운다")
    @Test
    fun rejectedCancelKeepsCredit() {
        // given
        val seeded = seedYearly()
        planChangeService.change(seeded.userId, downgrade, changedAt)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            tossResponse(400, """{"code":"NOT_CANCELABLE_PAYMENT","message":"취소할 수 없는 결제"}""")

        // when
        runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt) }

        // then
        assertThat(charge(seeded.chargeId).status).isEqualTo(TossBillingChargeStatus.DONE)
        assertThat(charge(seeded.chargeId).creditForfeit).isZero()
        assertThat(subscription(seeded).creditAmount).isEqualTo(32_971L)
    }

    @DisplayName("환불을 마친 회차를 다시 환불하면 거절하고 적립금을 두 번 회수하지 않는다")
    @Test
    fun duplicateRefundForfeitsOnce() {
        // given
        val seeded = seedYearly(credit = 12_000L)
        val older = persistCharge(seeded, approvedAt = paidAt.minusMonths(3))
        recordGrant(seeded, source = older, credit = 5_000L, periodEnd = paidAt)
        recordGrant(seeded, source = seeded.chargeId, credit = 7_000L, periodEnd = yearDue)
        cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt)

        // when
        val second = runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt) }

        // then
        assertThat(second.isFailure).isTrue()
        assertThat(subscription(seeded).creditAmount).isEqualTo(5_000L)
        verify(exactly = 1) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    @DisplayName("회수할 때 잔액이 모자라면 회수하지 않고 취소는 마친 뒤 정산 검토로 남긴다")
    @Test
    fun shortfallAtCompleteNeedsReview() {
        // given
        val seeded = seedYearly(credit = 7_000L)
        recordGrant(seeded, source = seeded.chargeId, credit = 7_000L, periodEnd = yearDue)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns TossApiResponse(0, null, null)
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns tossResponse(200, """{"status":"CANCELED"}""")
        runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt) }
        useCredit(seeded, 4_000L)

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))

        // then
        val charge = charge(seeded.chargeId)
        assertThat(charge.status).isEqualTo(TossBillingChargeStatus.CANCELED)
        assertThat(charge.refundReviewReason).isEqualTo(BillingRefundReviewReason.FORFEIT_SHORTFALL)
        assertThat(subscription(seeded).creditAmount).isEqualTo(3_000L)
    }

    private fun refundError(seeded: Seeded): Throwable? =
        runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null, refundAt) }.exceptionOrNull()

    private fun assertReview(
        error: Throwable?,
        seeded: Seeded,
        reason: BillingRefundReviewReason,
    ) {
        assertThat((error as? CustomException)?.getExceptionType())
            .isEqualTo(BillingChargeCancelExceptionType.REFUND_REVIEW_REQUIRED)
        val charge = charge(seeded.chargeId)
        assertThat(charge.status).isEqualTo(TossBillingChargeStatus.DONE)
        assertThat(charge.refundReviewReason).isEqualTo(reason)
        assertThat(charge.refundReviewAt).isNotNull()
        verify(exactly = 0) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    private fun charge(id: Long): TossBillingCharge = chargeRepository.findById(id).orElseThrow()

    private fun subscription(seeded: Seeded): TossBillingSubscription =
        subscriptionRepository.findById(seeded.subscriptionId).orElseThrow()

    private fun useCredit(
        seeded: Seeded,
        amount: Long,
    ) {
        val subscription = subscription(seeded)
        subscription.useCredit(amount)
        subscriptionRepository.saveAndFlush(subscription)
    }

    private fun recordGrant(
        seeded: Seeded,
        source: Long?,
        credit: Long,
        periodEnd: LocalDateTime,
        chargeId: Long? = null,
    ) {
        val change =
            TossBillingPlanChange(
                userId = seeded.userId,
                subscriptionId = seeded.subscriptionId,
                fromCycleMonths = 12,
                toCycleMonths = if (chargeId == null) 3 else 6,
                periodEndAt = periodEnd,
                quote = PlanChangeQuote(365, 364, credit, 0L, 0L, 0L, credit),
                sourceChargeId = source,
            )
        chargeId?.let(change::attachCharge)
        change.markDone()
        planChangeRepository.saveAndFlush(change)
    }

    private fun persistCharge(
        seeded: Seeded,
        approvedAt: LocalDateTime,
        creditUsed: Long = 0L,
        subscriptionLinked: Boolean = true,
    ): Long {
        val charge =
            newCharge(seeded, "x-${UUID.randomUUID()}", subscriptionLinked, creditUsed)
                .also { it.markDone(paymentKey = "pk-${UUID.randomUUID()}", raw = null, approvedAt = approvedAt) }
        return chargeRepository.saveAndFlush(charge).id
    }

    private fun newCharge(
        seeded: Seeded,
        orderId: String,
        subscriptionLinked: Boolean,
        creditUsed: Long = 0L,
    ): TossBillingCharge =
        TossBillingCharge(
            userId = seeded.userId,
            subscriptionId = seeded.subscriptionId.takeIf { subscriptionLinked },
            billingMethod = methodRepository.findById(seeded.methodId).orElseThrow(),
            orderId = orderId,
            orderName = "IdolGlow Glow Pass 1년",
            amount = 47_000L,
            creditUsed = creditUsed,
        )

    private fun seedYearly(
        credit: Long = 0L,
        chargeCreditUsed: Long = 0L,
        nextBillingAt: LocalDateTime = yearDue,
    ): Seeded {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = userJpaRepository.save(User(email = "rc$token@test.com", nickname = Nickname.of("r$token")))
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = "bk-$token",
                    isDefault = true,
                ),
            )
        val subscription =
            subscriptionRepository.save(
                TossBillingSubscription(
                    userId = user.id,
                    billingMethod = method,
                    orderName = "IdolGlow Glow Pass 1년",
                    amount = 47_000L,
                    nextBillingAt = nextBillingAt,
                    lastChargedAt = paidAt,
                    cycleMonths = 12,
                    creditAmount = credit,
                ),
            )
        val charge =
            TossBillingCharge(
                userId = user.id,
                subscriptionId = subscription.id,
                billingMethod = method,
                orderId = "sub-${subscription.id}-$token",
                orderName = subscription.orderName,
                amount = 47_000L - chargeCreditUsed,
                creditUsed = chargeCreditUsed,
            ).also { it.markDone(paymentKey = PAYMENT_KEY, raw = null, approvedAt = paidAt) }
        return Seeded(user.id, method.id, subscription.id, chargeRepository.saveAndFlush(charge).id)
    }

    private fun canceledResponse(): TossApiResponse = tossResponse(200, """{"status":"CANCELED"}""")

    private fun tossResponse(
        status: Int,
        body: String,
    ): TossApiResponse = TossApiResponse(status, objectMapper.readTree(body), body)

    private data class Seeded(
        val userId: Long,
        val methodId: Long,
        val subscriptionId: Long,
        val chargeId: Long,
    )

    companion object {
        private const val PAYMENT_KEY = "pay-refund-credit-test"
    }
}
