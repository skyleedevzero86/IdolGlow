package com.sleekydz86.idolglow.user.user.application

import com.ninjasquad.springmockk.MockkBean
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.auth.AuthExceptionType
import com.sleekydz86.idolglow.payment.application.BillingPlanChangeService
import com.sleekydz86.idolglow.payment.application.PlanChangeCommand
import com.sleekydz86.idolglow.payment.application.TossBillingService
import com.sleekydz86.idolglow.payment.application.dto.ChargeTossBillingRequest
import com.sleekydz86.idolglow.payment.application.dto.IssueTossBillingKeyRequest
import com.sleekydz86.idolglow.payment.application.dto.RetryTossBillingChargeRequest
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingCustomer
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingCustomerJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.support.PostgresIntegrationTest
import com.sleekydz86.idolglow.support.PostgresReservationFixture
import com.sleekydz86.idolglow.user.user.domain.User
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.verify
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.DisplayName
import org.junit.jupiter.api.Test
import org.springframework.beans.factory.annotation.Autowired
import org.springframework.jdbc.core.JdbcTemplate
import tools.jackson.databind.ObjectMapper
import java.time.LocalDateTime
import java.util.UUID

@DisplayName("막힌 계정의 요청은 토스 결제까지 가지 않는다")
class BlockedAccountChargePostgresTest : PostgresIntegrationTest() {
    @Autowired private lateinit var fixture: PostgresReservationFixture

    @Autowired private lateinit var tossBillingService: TossBillingService

    @Autowired private lateinit var planChangeService: BillingPlanChangeService

    @Autowired private lateinit var userWithdrawalService: UserWithdrawalService

    @Autowired private lateinit var methodRepository: TossBillingMethodJpaRepository

    @Autowired private lateinit var subscriptionRepository: TossBillingSubscriptionJpaRepository

    @Autowired private lateinit var chargeRepository: TossBillingChargeJpaRepository

    @Autowired private lateinit var customerRepository: TossBillingCustomerJpaRepository

    @Autowired private lateinit var jdbcTemplate: JdbcTemplate

    @MockkBean private lateinit var tossPaymentsApiClient: TossPaymentsApiClient

    private val objectMapper = ObjectMapper()

    @BeforeEach
    fun setUp() {
        clearMocks(tossPaymentsApiClient)
        every { tossPaymentsApiClient.getPaymentByOrderId(any()) } returns TossApiResponse(NOT_FOUND, null, null)
        every {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        } answers { approved(arg(AMOUNT_ARG)) }
        every { tossPaymentsApiClient.issueBillingKey(any(), any()) } returns
            toss("""{"billingKey":"bk-new-${UUID.randomUUID()}","card":{"number":"4330"}}""")
    }

    @DisplayName("L6 일시 정지된 구독이 있는 탈퇴 계정이 카드를 등록해도 토스 카드 발급과 결제 호출이 없다")
    @Test
    fun withdrawnMemberCardRegistrationNeverReachesToss() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.PAUSED)
        val customerKey = UUID.randomUUID().toString()
        customerRepository.save(TossBillingCustomer(userId = user.id, customerKey = customerKey))
        userWithdrawalService.withdraw(user.id)
        val request = IssueTossBillingKeyRequest(authKey = "auth-${user.id}", customerKey = customerKey)

        // when
        val thrown = assertThrows(CustomException::class.java) { tossBillingService.issueBillingKey(user.id, request) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        verify(exactly = 0) { tossPaymentsApiClient.issueBillingKey(any(), any()) }
        verifyCharged(0)
        assertEquals(0, chargeRepository.findAllByUserIdOrderByIdDesc(user.id).size)
        assertEquals(TossBillingSubscriptionStatus.PAUSED, subscriptionOf(user).status)
    }

    @DisplayName("L8 정지된 계정이 실패 회차를 다시 결제해도 토스 결제 호출이 없고 회차는 실패 그대로다")
    @Test
    fun suspendedMemberRetryNeverReachesToss() {
        // given
        val user = fixture.persistUser()
        val method = subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        val chargeId = failedCharge(user, method)
        suspend(user)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                tossBillingService.retryFailedCharge(user.id, chargeId, RetryTossBillingChargeRequest(method.id))
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_SUSPENDED, thrown.getExceptionType())
        verifyCharged(0)
        val charge = chargeRepository.findById(chargeId).orElseThrow()
        assertEquals(TossBillingChargeStatus.FAILED, charge.status)
    }

    @DisplayName("L9 정지된 계정이 1년권으로 바꿔도 토스 결제 호출이 없고 결제 내역이 생기지 않는다")
    @Test
    fun suspendedMemberPlanChangeNeverReachesToss() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        suspend(user)
        val preview = planChangeService.preview(user.id, YEARLY_MONTHS)
        val command = PlanChangeCommand(YEARLY_MONTHS, preview.cardAmount, preview.creditAdded)

        // when
        val thrown = assertThrows(CustomException::class.java) { planChangeService.change(user.id, command) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_SUSPENDED, thrown.getExceptionType())
        verifyCharged(0)
        assertEquals(0, chargeRepository.findAllByUserIdOrderByIdDesc(user.id).size)
        assertEquals(1, subscriptionOf(user).cycleMonths)
    }

    @DisplayName("L10 정지된 계정이 바로 결제해도 토스 결제 호출이 없고 결제 내역이 생기지 않는다")
    @Test
    fun suspendedMemberChargeNowNeverReachesToss() {
        // given
        val user = fixture.persistUser()
        subscribe(user, TossBillingSubscriptionStatus.ACTIVE)
        suspend(user)

        // when
        val thrown =
            assertThrows(CustomException::class.java) {
                tossBillingService.chargeNow(
                    user.id,
                    ChargeTossBillingRequest(amount = SUBSCRIPTION_AMOUNT, orderName = "바로 결제"),
                )
            }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_SUSPENDED, thrown.getExceptionType())
        verifyCharged(0)
        assertEquals(0, chargeRepository.findAllByUserIdOrderByIdDesc(user.id).size)
    }

    @DisplayName("L11 탈퇴 계정이 기본 카드를 바꿔도 기본 카드와 구독 결제 카드가 그대로다")
    @Test
    fun withdrawnMemberCannotChangeDefaultMethod() {
        // given
        val user = fixture.persistUser()
        val current = subscribe(user, TossBillingSubscriptionStatus.PAUSED)
        val other =
            methodRepository.save(
                TossBillingMethod(
                    userId = user.id,
                    customerKey = "idolglow-user-${user.id}",
                    billingKey = "bk-other-${user.id}",
                    isDefault = false,
                ),
            )
        userWithdrawalService.withdraw(user.id)

        // when
        val thrown =
            assertThrows(CustomException::class.java) { tossBillingService.setDefaultMethod(user.id, other.id) }

        // then
        assertEquals(AuthExceptionType.ACCOUNT_WITHDRAWN, thrown.getExceptionType())
        assertEquals(true, methodRepository.findById(current.id).orElseThrow().isDefault)
        assertEquals(false, methodRepository.findById(other.id).orElseThrow().isDefault)
        assertEquals(current.id, subscriptionOf(user).billingMethod.id)
    }

    @DisplayName("L12 정지된 계정도 카드를 끌 수 있다")
    @Test
    fun suspendedMemberCanDeactivateMethod() {
        // given
        val user = fixture.persistUser()
        val method = subscribe(user, TossBillingSubscriptionStatus.CANCELED)
        suspend(user)
        every { tossPaymentsApiClient.deleteBillingKey(any()) } returns TossApiResponse(OK, null, null)

        // when
        tossBillingService.deactivateMethod(user.id, method.id)

        // then
        assertEquals(false, methodRepository.findById(method.id).orElseThrow().active)
    }

    private fun subscribe(
        owner: User,
        status: TossBillingSubscriptionStatus,
    ): TossBillingMethod {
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
                lastChargedAt = LocalDateTime.now().minusDays(1),
            ),
        )
        return method
    }

    private fun failedCharge(
        owner: User,
        method: TossBillingMethod,
    ): Long {
        val charge =
            TossBillingCharge(
                userId = owner.id,
                subscriptionId = subscriptionOf(owner).id,
                billingMethod = method,
                orderId = "sub-${owner.id}-${UUID.randomUUID()}",
                orderName = "시험 이용권",
                amount = SUBSCRIPTION_AMOUNT,
            ).also { it.markFailed("카드 거절", null) }
        return chargeRepository.save(charge).id
    }

    private fun subscriptionOf(user: User): TossBillingSubscription =
        subscriptionRepository.findAll().single { it.userId == user.id }

    private fun suspend(user: User) {
        jdbcTemplate.update("update users set account_status = 'SUSPENDED' where id = ?", user.id)
    }

    private fun verifyCharged(times: Int) {
        verify(exactly = times) {
            tossPaymentsApiClient.chargeBilling(any(), any(), any(), any(), any(), any(), any(), any())
        }
    }

    private fun approved(amount: Long): TossApiResponse =
        toss("""{"paymentKey":"pk-${UUID.randomUUID()}","status":"DONE","totalAmount":$amount}""")

    private fun toss(body: String): TossApiResponse = TossApiResponse(OK, objectMapper.readTree(body), body)

    companion object {
        private const val SUBSCRIPTION_AMOUNT = 4_900L
        private const val DAYS_LEFT = 20L
        private const val YEARLY_MONTHS = 12
        private const val OK = 200
        private const val NOT_FOUND = 404
        private const val AMOUNT_ARG = 2
    }
}
