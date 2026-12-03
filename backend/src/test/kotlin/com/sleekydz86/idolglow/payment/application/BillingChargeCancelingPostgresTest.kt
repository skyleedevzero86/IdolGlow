package com.sleekydz86.idolglow.payment.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingPlanChangeExceptionType
import com.sleekydz86.idolglow.payment.domain.BillingCycle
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
import com.sleekydz86.idolglow.user.user.infrastructure.UserJpaRepository
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.transaction.support.TransactionTemplate
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@DisplayName("빌링 회차 취소 중 상태 PostgreSQL")
class BillingChargeCancelingPostgresTest : PostgresIntegrationTest() {
    @Autowired
    private lateinit var cancelService: BillingChargeCancelService

    @Autowired
    private lateinit var executor: BillingChargeExecutor

    @Autowired
    private lateinit var planChangeService: BillingPlanChangeService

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
    private lateinit var transactionTemplate: TransactionTemplate

    @MockkBean
    private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()

    @BeforeEach
    fun setUp() {
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPayment(any()) } returns TossApiResponse(404, null, null)
    }

    @DisplayName("같은 회차를 동시에 취소하면 토스 취소는 한 번만 부르고 두 번째는 거절한다")
    @Test
    fun concurrentCancelCallsTossOnce() {
        // given
        val seeded = persistDoneCharge()
        val calls = AtomicInteger()
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } answers {
            calls.incrementAndGet()
            entered.countDown()
            release.await(10, TimeUnit.SECONDS)
            canceledResponse()
        }
        val first = Thread { runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null) } }

        // when
        first.start()
        assertTrue(entered.await(10, TimeUnit.SECONDS))
        val second = runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null) }
        release.countDown()
        first.join(10_000)

        // then
        assertTrue(second.exceptionOrNull() is IllegalArgumentException)
        assertEquals(1, calls.get())
        assertEquals(TossBillingChargeStatus.CANCELED, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription(seeded).status)
    }

    @DisplayName("토스가 취소를 거절하면 회차는 결제 완료로 돌아가고 구독은 그대로다")
    @Test
    fun rejectedCancelRevertsToDone() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            tossResponse(400, """{"code":"NOT_CANCELABLE_PAYMENT","message":"취소할 수 없는 결제"}""")

        // when
        val result = runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null) }

        // then
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(TossBillingChargeStatus.DONE, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
    }

    @DisplayName("토스 응답이 불확실하면 취소 중으로 남고 다시 취소해도 토스를 다시 부르지 않는다")
    @Test
    fun inconclusiveKeepsCanceling() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns TossApiResponse(0, null, null)

        // when
        val first = runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null) }
        val second = runCatching { cancelService.cancel(seeded.userId, seeded.chargeId, null) }

        // then
        assertTrue(first.exceptionOrNull() is IllegalStateException)
        assertTrue(second.exceptionOrNull() is IllegalArgumentException)
        assertEquals(TossBillingChargeStatus.CANCELING, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
        verify(exactly = 1) { tossPaymentsApiClient.cancel(any(), any(), any(), any()) }
    }

    @DisplayName("토스가 이미 취소된 결제라고 하면 취소를 마친다")
    @Test
    fun alreadyCanceledCompletes() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            tossResponse(400, """{"code":"ALREADY_CANCELED_PAYMENT","message":"이미 취소된 결제"}""")

        // when
        cancelService.cancel(seeded.userId, seeded.chargeId, null)

        // then
        assertEquals(TossBillingChargeStatus.CANCELED, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription(seeded).status)
    }

    @DisplayName("대사는 토스가 취소 완료면 회차 취소를 마치고 구독을 끝낸다")
    @Test
    fun reconcileCompletesCanceled() {
        // given
        val seeded = persistCancelingCharge()
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns tossResponse(200, """{"status":"CANCELED"}""")

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))

        // then
        val charge = charge(seeded)
        assertEquals(TossBillingChargeStatus.CANCELED, charge.status)
        assertNotNull(charge.canceledAt)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription(seeded).status)
    }

    @DisplayName("대사는 토스가 결제 완료면 회차를 되돌리고 구독을 그대로 둔다")
    @Test
    fun reconcileRevertsDone() {
        // given
        val seeded = persistCancelingCharge()
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns tossResponse(200, """{"status":"DONE"}""")

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))

        // then
        assertEquals(TossBillingChargeStatus.DONE, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
    }

    @DisplayName("대사는 2분이 지나지 않은 취소 중 회차를 토스에 묻지 않는다")
    @Test
    fun reconcileSkipsRecent() {
        // given
        val seeded = persistCancelingCharge()
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns tossResponse(200, """{"status":"CANCELED"}""")

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now())

        // then
        assertEquals(TossBillingChargeStatus.CANCELING, charge(seeded).status)
        verify(exactly = 0) { tossPaymentsApiClient.getPayment(any()) }
    }

    @DisplayName("대사는 토스 조회에 실패한 취소 중 회차를 그대로 둔다")
    @Test
    fun reconcileLeavesUnknown() {
        // given
        val seeded = persistCancelingCharge()
        every { tossPaymentsApiClient.getPayment(any()) } returns TossApiResponse(500, null, null)

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))

        // then
        assertEquals(TossBillingChargeStatus.CANCELING, charge(seeded).status)
        assertEquals(TossBillingSubscriptionStatus.ACTIVE, subscription(seeded).status)
    }

    @DisplayName("취소 중 회차가 있으면 이용권 변경을 거절하고 구독과 회차는 그대로다")
    @Test
    fun planChangeBlockedWhileCanceling() {
        // given
        val seeded = persistCancelingCharge()
        val before = subscription(seeded)

        // when
        val error =
            runCatching {
                planChangeService.change(seeded.userId, PlanChangeCommand(3, 0L, 0L))
            }.exceptionOrNull()

        // then
        assertEquals(
            BillingPlanChangeExceptionType.CHARGE_PENDING,
            (error as? CustomException)?.getExceptionType(),
            "error=$error",
        )
        assertEquals(before.cycleMonths, subscription(seeded).cycleMonths)
        assertEquals(TossBillingChargeStatus.CANCELING, charge(seeded).status)
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @DisplayName("취소 중인 이번 기간 회차는 정기결제가 다시 승인하지 않는다")
    @Test
    fun cancelingPeriodChargeIsNotChargedAgain() {
        // given
        val due = LocalDateTime.of(2026, 11, 1, 9, 0)
        val seeded = persistDoneCharge(due)
        val charge = charge(seeded)
        charge.markCanceling(LocalDateTime.now())
        chargeRepository.saveAndFlush(charge)

        // when
        executor.chargeSubscription(seeded.subscriptionId, due)

        // then
        assertEquals(TossBillingChargeStatus.CANCELING, charge(seeded).status)
        verify(exactly = 0) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    @DisplayName("취소를 마치면 토스 취소 거래 키를 남기고 해지된 구독의 자동 갱신을 끈다")
    @Test
    fun cancelStoresTransactionKeyAndStopsAutoRenew() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            tossResponse(200, """{"status":"CANCELED","cancels":[{"transactionKey":"txrd-first"}]}""")

        // when
        cancelService.cancel(seeded.userId, seeded.chargeId, null)

        // then
        assertEquals("txrd-first", charge(seeded).cancelTransactionKey)
        val subscription = subscription(seeded)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription.status)
        assertFalse(subscription.autoRenew)
    }

    @DisplayName("대사가 취소를 마치면 토스 조회 응답의 마지막 취소 거래 키를 남긴다")
    @Test
    fun reconcileStoresTransactionKey() {
        // given
        val seeded = persistCancelingCharge()
        every { tossPaymentsApiClient.getPayment(PAYMENT_KEY) } returns
            tossResponse(
                200,
                """{"status":"CANCELED","cancels":[{"transactionKey":"txrd-old"},{"transactionKey":"txrd-last"}]}""",
            )

        // when
        reconcileScheduler.reconcileCancelingCharges(LocalDateTime.now().plusMinutes(3))

        // then
        assertEquals("txrd-last", charge(seeded).cancelTransactionKey)
    }

    @DisplayName("이미 취소된 결제 응답처럼 거래 키가 없으면 취소는 마치고 거래 키는 비워 둔다")
    @Test
    fun alreadyCanceledLeavesTransactionKeyEmpty() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns
            tossResponse(400, """{"code":"ALREADY_CANCELED_PAYMENT","message":"이미 취소된 결제"}""")

        // when
        cancelService.cancel(seeded.userId, seeded.chargeId, null)

        // then
        val charge = charge(seeded)
        assertEquals(TossBillingChargeStatus.CANCELED, charge.status)
        assertNull(charge.cancelTransactionKey)
    }

    @DisplayName("다른 거래가 구독을 잠그고 바꾸는 동안 취소 완료는 기다렸다가 바뀐 값을 덮어쓰지 않는다")
    @Test
    fun completeWaitsForSubscriptionLock() {
        // given
        val seeded = persistDoneCharge()
        every { tossPaymentsApiClient.cancel(any(), any(), any(), any()) } returns canceledResponse()
        val locked = CountDownLatch(1)
        val release = CountDownLatch(1)
        val holder =
            Thread {
                transactionTemplate.executeWithoutResult {
                    val held = subscriptionRepository.findByIdForUpdate(seeded.subscriptionId)!!
                    held.changePlan(BillingCycle.QUARTERLY, CHANGED_ORDER_NAME, LocalDateTime.now(), charged = false)
                    subscriptionRepository.flush()
                    locked.countDown()
                    release.await(10, TimeUnit.SECONDS)
                }
            }
        holder.start()
        assertTrue(locked.await(10, TimeUnit.SECONDS))
        val canceler = Thread { cancelService.cancel(seeded.userId, seeded.chargeId, null) }

        // when
        canceler.start()
        Thread.sleep(LOCK_WAIT_MILLIS)
        release.countDown()
        holder.join(10_000)
        canceler.join(10_000)

        // then
        val subscription = subscription(seeded)
        assertEquals(TossBillingSubscriptionStatus.CANCELED, subscription.status)
        assertEquals(BillingCycle.QUARTERLY.months, subscription.cycleMonths)
        assertEquals(CHANGED_ORDER_NAME, subscription.orderName)
        assertEquals(TossBillingChargeStatus.CANCELED, charge(seeded).status)
    }

    private fun charge(seeded: SeededCharge): TossBillingCharge =
        chargeRepository.findById(seeded.chargeId).orElseThrow()

    private fun subscription(seeded: SeededCharge): TossBillingSubscription =
        subscriptionRepository.findById(seeded.subscriptionId).orElseThrow()

    private fun canceledResponse(): TossApiResponse = tossResponse(200, """{"status":"CANCELED"}""")

    private fun tossResponse(
        status: Int,
        body: String,
    ): TossApiResponse = TossApiResponse(status, objectMapper.readTree(body), body)

    private fun persistCancelingCharge(): SeededCharge {
        val seeded = persistDoneCharge()
        val charge = charge(seeded)
        charge.markCanceling(LocalDateTime.now())
        chargeRepository.saveAndFlush(charge)
        return seeded
    }

    private fun persistDoneCharge(due: LocalDateTime? = null): SeededCharge {
        val token =
            UUID
                .randomUUID()
                .toString()
                .replace("-", "")
                .take(8)
        val user = userJpaRepository.save(User(email = "bc$token@test.com", nickname = Nickname.of("c$token")))
        val method =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = "bk-${user.id}",
                    isDefault = true,
                ),
            )
        val subscription =
            subscriptionRepository.save(
                TossBillingSubscription(
                    userId = user.id,
                    billingMethod = method,
                    orderName = BillingDefaults.DEFAULT_ORDER_NAME,
                    amount = BillingDefaults.MONTHLY_AMOUNT,
                    nextBillingAt = due ?: LocalDateTime.now().plusDays(20),
                    lastChargedAt = LocalDateTime.now().minusDays(1),
                ),
            )
        val charge =
            TossBillingCharge(
                userId = user.id,
                subscriptionId = subscription.id,
                billingMethod = method,
                orderId =
                    due?.let { BillingChargeExecutor.periodOrderId(subscription.id, it) }
                        ?: "sub-${subscription.id}-$token",
                orderName = subscription.orderName,
                amount = subscription.amount,
            ).also { it.markDone(paymentKey = PAYMENT_KEY, raw = null, approvedAt = LocalDateTime.now().minusDays(1)) }
        return SeededCharge(user.id, subscription.id, chargeRepository.save(charge).id)
    }

    private data class SeededCharge(
        val userId: Long,
        val subscriptionId: Long,
        val chargeId: Long,
    )

    companion object {
        private const val PAYMENT_KEY = "pay-cancel-test"
        private const val CHANGED_ORDER_NAME = "IdolGlow Glow Pass 3개월"
        private const val LOCK_WAIT_MILLIS = 1_500L
    }
}
