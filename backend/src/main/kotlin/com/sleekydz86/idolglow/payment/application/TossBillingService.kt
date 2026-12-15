package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.config.TossPaymentProperties
import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingStartExceptionType
import com.sleekydz86.idolglow.global.support.IdolGlowDateTimes
import com.sleekydz86.idolglow.payment.application.dto.ChargeTossBillingRequest
import com.sleekydz86.idolglow.payment.application.dto.IssueTossBillingKeyRequest
import com.sleekydz86.idolglow.payment.application.dto.RetryTossBillingChargeRequest
import com.sleekydz86.idolglow.payment.application.dto.StartTossBillingSubscriptionRequest
import com.sleekydz86.idolglow.payment.application.dto.TossBillingChargeResponse
import com.sleekydz86.idolglow.payment.application.dto.TossBillingClientConfigResponse
import com.sleekydz86.idolglow.payment.application.dto.TossBillingMethodResponse
import com.sleekydz86.idolglow.payment.application.dto.TossBillingOverviewResponse
import com.sleekydz86.idolglow.payment.application.dto.TossBillingSubscriptionResponse
import com.sleekydz86.idolglow.payment.domain.BillingCycle
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingCustomer
import com.sleekydz86.idolglow.payment.domain.TossBillingMethod
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscriptionStatus
import com.sleekydz86.idolglow.payment.domain.awaitFirstCharge
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeAttemptJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingCustomerJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingDueClaimRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import com.sleekydz86.idolglow.user.user.application.ActiveAccountGuard
import org.slf4j.LoggerFactory
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Lazy
import org.springframework.dao.DataIntegrityViolationException
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Propagation
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime
import java.util.UUID

@Service
@Suppress("TooManyFunctions")
class TossBillingService(
    private val tossPaymentProperties: TossPaymentProperties,
    private val tossPaymentsApiClient: TossPaymentsApiClient,
    private val methodRepository: TossBillingMethodJpaRepository,
    private val customerRepository: TossBillingCustomerJpaRepository,
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val attemptRepository: TossBillingChargeAttemptJpaRepository,
    private val dueClaimRepository: TossBillingDueClaimRepository,
    private val billingChargeExecutor: BillingChargeExecutor,
    private val billingKeyDeletionService: BillingKeyDeletionService,
    private val billingStartPolicy: BillingStartPolicy,
    private val activeAccountGuard: ActiveAccountGuard,
    @Lazy private val self: TossBillingService,
    @param:Value("\${app.frontend-base-url:http://localhost:3000}")
    private val frontendBaseUrl: String,
    @param:Value("\${payment.toss.billing.default-amount:${BillingDefaults.MONTHLY_AMOUNT}}")
    private val defaultAmount: Long,
    @param:Value("\${payment.toss.billing.default-order-name:${BillingDefaults.DEFAULT_ORDER_NAME}}")
    private val defaultOrderName: String,
) {
    fun clientConfig(userId: Long): TossBillingClientConfigResponse {
        require(tossPaymentProperties.clientKey.isNotBlank()) { "payment.toss.client-key 가 비어 있습니다." }
        val base = frontendBaseUrl.trim().trimEnd('/')
        return TossBillingClientConfigResponse(
            clientKey = tossPaymentProperties.clientKey.trim(),
            customerKey = customerKeyOf(userId),
            successUrl = "$base/billing/success",
            failUrl = "$base/billing/fail",
        )
    }

    @Transactional(readOnly = true)
    fun overview(userId: Long): TossBillingOverviewResponse {
        val methods = methodRepository.findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId)
        val defaultMethod = methods.firstOrNull { it.isDefault } ?: methods.firstOrNull()
        val subscription =
            subscriptionRepository
                .findByUserIdAndPlanCode(userId, PLAN_MONTHLY)
                ?.also { it.finalizeCanceledIfEnded() }
                ?.takeIf { it.status != TossBillingSubscriptionStatus.CANCELED }
        val charges =
            chargeRepository
                .findAllByUserIdOrderByIdDesc(userId)
                .take(BillingDefaults.OVERVIEW_CHARGE_LIMIT)
        val attemptsByCharge =
            attemptRepository
                .findAllByChargeIdInOrderByChargeIdAscAttemptNoAsc(charges.map { it.id })
                .groupBy { it.chargeId }
        return TossBillingOverviewResponse(
            method = defaultMethod?.let(TossBillingMethodResponse::from),
            methods = methods.map(TossBillingMethodResponse::from),
            subscription = subscription?.let(TossBillingSubscriptionResponse::from),
            charges =
                charges.map { charge ->
                    TossBillingChargeResponse.from(charge, attemptsByCharge[charge.id].orEmpty())
                },
        )
    }

    fun issueBillingKey(
        userId: Long,
        request: IssueTossBillingKeyRequest,
    ): TossBillingMethodResponse {
        activeAccountGuard.assertActive(userId)
        val saved = self.persistBillingKey(userId, request)
        val resumedId = self.resumePausedSubscription(userId, saved.id)
        if (resumedId != null) {
            runCatching { billingChargeExecutor.chargeSubscription(resumedId) }
        }
        return saved
    }

    @Transactional
    fun persistBillingKey(
        userId: Long,
        request: IssueTossBillingKeyRequest,
    ): TossBillingMethodResponse {
        requireEnabled()
        val expectedCustomerKey = customerKeyOf(userId)
        require(request.customerKey == expectedCustomerKey) { "customerKey가 일치하지 않습니다." }

        val response =
            tossPaymentsApiClient.issueBillingKey(
                authKey = request.authKey.trim(),
                customerKey = request.customerKey.trim(),
            )
        if (!response.isSuccess2xx || response.json == null) {
            val message = response.json?.path("message")?.asText(null) ?: response.rawBody ?: "빌링키 발급에 실패했습니다."
            throw IllegalStateException(message)
        }

        val json = response.json
        val billingKey =
            json.path("billingKey").asText(null)?.trim()
                ?: throw IllegalStateException("빌링키 응답이 비어 있습니다.")
        val card = json.path("card")
        val existingActive = methodRepository.findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId)
        val makeDefault = request.setAsDefault || existingActive.isEmpty()
        if (makeDefault) {
            existingActive.forEach { it.clearDefault() }
        }

        val saved =
            methodRepository.save(
                TossBillingMethod(
                    userId = userId,
                    customerKey = expectedCustomerKey,
                    billingKey = billingKey,
                    cardCompany = json.path("cardCompany").asText(null) ?: card.path("company").asText(null),
                    cardNumber = json.path("cardNumber").asText(null) ?: card.path("number").asText(null),
                    cardType = card.path("cardType").asText(null),
                    ownerType = card.path("ownerType").asText(null),
                    authenticatedAt = parseDateTime(json.path("authenticatedAt").asText(null)),
                    active = true,
                    isDefault = makeDefault,
                ),
            )

        if (makeDefault) {
            subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)?.let { sub ->
                if (sub.status != TossBillingSubscriptionStatus.CANCELED) {
                    sub.billingMethod = saved
                }
            }
        }
        return TossBillingMethodResponse.from(saved)
    }

    @Transactional
    fun setDefaultMethod(
        userId: Long,
        methodId: Long,
    ): TossBillingMethodResponse {
        activeAccountGuard.assertActive(userId)
        val method =
            methodRepository.findByIdAndUserIdAndActiveTrue(methodId, userId)
                ?: throw IllegalArgumentException("결제 수단을 찾을 수 없습니다. methodId=$methodId")
        methodRepository.findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId).forEach { it.clearDefault() }
        method.markAsDefault()
        subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)?.let { sub ->
            if (sub.status != TossBillingSubscriptionStatus.CANCELED) {
                sub.billingMethod = method
            }
        }
        return TossBillingMethodResponse.from(method)
    }

    fun deactivateMethod(
        userId: Long,
        methodId: Long,
    ): TossBillingMethodResponse = billingKeyDeletionService.deactivate(userId, methodId)

    @Transactional
    fun resumePausedSubscription(
        userId: Long,
        methodId: Long,
    ): Long? {
        val paused = subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY) ?: return null
        return if (paused.status != TossBillingSubscriptionStatus.PAUSED) {
            methodRepository.findById(methodId).orElse(null)?.takeIf { it.isDefault }?.let {
                paused.billingMethod = it
            }
            null
        } else {
            val method =
                methodRepository.findById(methodId).orElseThrow {
                    IllegalArgumentException("결제 수단을 찾을 수 없습니다. methodId=$methodId")
                }
            paused.billingMethod = method
            paused.status = TossBillingSubscriptionStatus.ACTIVE
            paused.failCount = 0
            paused.retryAt = null
            paused.nextBillingAt = LocalDateTime.now()
            paused.awaitFirstCharge()
            paused.id
        }
    }

    fun startSubscription(
        userId: Long,
        request: StartTossBillingSubscriptionRequest,
    ): TossBillingSubscriptionResponse {
        val started =
            try {
                self.saveSubscription(userId, request)
            } catch (ex: DataIntegrityViolationException) {
                log.warn("구독 시작 동시 요청 충돌 userId={} cause={}", userId, ex.mostSpecificCause.message)
                throw CustomException(BillingStartExceptionType.START_IN_PROGRESS)
            }
        started.chargeId?.let { billingChargeExecutor.chargePrepared(it) }
        return self.subscriptionResponse(started.subscriptionId)
    }

    @Transactional
    fun saveSubscription(
        userId: Long,
        request: StartTossBillingSubscriptionRequest,
    ): StartedSubscription {
        activeAccountGuard.assertActive(userId)
        requireEnabled()
        val method =
            resolveDefaultMethod(userId)
                ?: throw IllegalArgumentException("등록된 결제 수단이 없습니다. 먼저 카드를 등록하세요.")

        val cycle = BillingCycle.ofMonths(request.cycleMonths)
        require(request.autoRenew || request.chargeImmediately) {
            "이번 기간만 이용은 지금 결제하고 시작할 때만 고를 수 있습니다."
        }
        val amount = if (cycle == BillingCycle.MONTHLY) defaultAmount else cycle.amount
        val orderName = request.orderName.ifBlank { defaultOrderName }
        val now = LocalDateTime.now()
        val requestId = request.requestId ?: UUID.randomUUID().toString()
        val existing = subscriptionRepository.findByUserIdAndPlanCodeForUpdate(userId, PLAN_MONTHLY)
        existing?.let { billingStartPolicy.replay(it, requestId) }?.let { return it }
        existing?.let { billingStartPolicy.assertCanStart(it, now) }
        val subscription =
            if (existing == null) {
                TossBillingSubscription(
                    userId = userId,
                    billingMethod = method,
                    planCode = PLAN_MONTHLY,
                    orderName = orderName,
                    amount = amount,
                    status = TossBillingSubscriptionStatus.ACTIVE,
                    nextBillingAt = if (request.chargeImmediately) now else now.plusMonths(1),
                    cycleMonths = cycle.months,
                    autoRenew = request.autoRenew,
                    awaitingFirstCharge = true,
                )
            } else {
                existing.billingMethod = method
                existing.orderName = orderName
                existing.amount = amount
                existing.cycleMonths = cycle.months
                existing.autoRenew = request.autoRenew
                existing.status = TossBillingSubscriptionStatus.ACTIVE
                existing.failCount = 0
                existing.retryAt = null
                existing.endsAt = null
                existing.awaitFirstCharge()
                if (request.chargeImmediately) {
                    existing.nextBillingAt = now
                } else if (existing.nextBillingAt == null) {
                    existing.nextBillingAt = now.plusMonths(1)
                }
                existing
            }
        val saved = subscriptionRepository.saveAndFlush(subscription)
        val chargeId = if (request.chargeImmediately) billingStartPolicy.openStartCharge(saved, requestId) else null
        return StartedSubscription(saved.id, chargeId)
    }

    @Transactional(readOnly = true)
    fun subscriptionResponse(subscriptionId: Long): TossBillingSubscriptionResponse {
        val subscription =
            subscriptionRepository.findWithBillingMethodById(subscriptionId)
                ?: throw IllegalArgumentException("구독을 찾을 수 없습니다. subscriptionId=$subscriptionId")
        return TossBillingSubscriptionResponse.from(subscription)
    }

    @Transactional
    fun cancelSubscription(userId: Long): TossBillingSubscriptionResponse {
        val subscription =
            subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)
                ?: throw IllegalArgumentException("구독 정보가 없습니다.")
        subscription.scheduleCancel()
        return TossBillingSubscriptionResponse.from(subscription)
    }

    @Transactional
    fun withdrawCancelSubscription(userId: Long): TossBillingSubscriptionResponse {
        activeAccountGuard.assertActive(userId)
        val subscription =
            subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)
                ?: throw IllegalArgumentException("구독 정보가 없습니다.")
        subscription.withdrawCancel()
        return TossBillingSubscriptionResponse.from(subscription)
    }

    fun chargeNow(
        userId: Long,
        request: ChargeTossBillingRequest,
    ): TossBillingChargeResponse {
        activeAccountGuard.assertActive(userId)
        val context = self.loadOneOffChargeContext(userId, request)
        val charge =
            billingChargeExecutor.chargeOneOff(
                userId = userId,
                methodId = context.method.id,
                amount = context.amount,
                orderName = context.orderName,
            )
        return self.chargeResponse(charge.id)
    }

    fun retryFailedCharge(
        userId: Long,
        chargeId: Long,
        request: RetryTossBillingChargeRequest,
    ): TossBillingChargeResponse {
        activeAccountGuard.assertActive(userId)
        val method = self.prepareRetryContext(userId, chargeId, request)
        billingChargeExecutor.retryFailedCharge(chargeId, method)
        return self.chargeResponse(chargeId)
    }

    @Transactional
    fun prepareRetryContext(
        userId: Long,
        chargeId: Long,
        request: RetryTossBillingChargeRequest,
    ): TossBillingMethod {
        requireEnabled()
        val charge =
            chargeRepository.findById(chargeId).orElseThrow {
                IllegalArgumentException("결제 회차를 찾을 수 없습니다. chargeId=$chargeId")
            }
        require(charge.userId == userId) { "본인 결제 회차만 재결제할 수 있습니다. chargeId=$chargeId" }
        require(charge.status == TossBillingChargeStatus.FAILED) {
            "실패한 회차만 다른 카드로 재결제할 수 있습니다. status=${charge.status}"
        }
        val method =
            methodRepository.findByIdAndUserIdAndActiveTrue(request.methodId, userId)
                ?: throw IllegalArgumentException("결제 수단을 찾을 수 없습니다. methodId=${request.methodId}")
        if (request.setAsDefault) {
            methodRepository
                .findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId)
                .forEach { it.clearDefault() }
            method.markAsDefault()
            subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)?.let { sub ->
                if (sub.status != TossBillingSubscriptionStatus.CANCELED) {
                    sub.billingMethod = method
                }
            }
        }
        return method
    }

    @Transactional(readOnly = true)
    fun chargeResponse(chargeId: Long): TossBillingChargeResponse {
        val charge =
            chargeRepository.findById(chargeId).orElseThrow {
                IllegalArgumentException("결제 회차를 찾을 수 없습니다. chargeId=$chargeId")
            }
        val attempts = attemptRepository.findAllByChargeIdOrderByAttemptNoAsc(chargeId)
        return TossBillingChargeResponse.from(charge, attempts)
    }

    @Transactional(readOnly = true)
    fun loadOneOffChargeContext(
        userId: Long,
        request: ChargeTossBillingRequest,
    ): OneOffChargeContext {
        requireEnabled()
        val method =
            resolveDefaultMethod(userId)
                ?: throw IllegalArgumentException("등록된 결제 수단이 없습니다.")
        val subscription = subscriptionRepository.findByUserIdAndPlanCode(userId, PLAN_MONTHLY)
        val amount = if (request.amount > 0) request.amount else (subscription?.amount ?: defaultAmount)
        val orderName = request.orderName.ifBlank { subscription?.orderName ?: defaultOrderName }
        return OneOffChargeContext(method = method, amount = amount, orderName = orderName)
    }

    data class OneOffChargeContext(
        val method: TossBillingMethod,
        val amount: Long,
        val orderName: String,
    )

    @Transactional
    fun findDueSubscriptionIds(now: LocalDateTime = LocalDateTime.now()): List<Long> {
        if (!tossPaymentProperties.enabled) {
            return emptyList()
        }
        return dueClaimRepository.claimDueSubscriptionIds(now)
    }

    fun chargeOne(subscriptionId: Long): Boolean =
        runCatching {
            billingChargeExecutor.chargeSubscription(subscriptionId)
            true
        }.getOrDefault(false)

    private fun resolveDefaultMethod(userId: Long): TossBillingMethod? =
        methodRepository.findByUserIdAndActiveTrueAndIsDefaultTrue(userId)
            ?: methodRepository.findAllByUserIdAndActiveTrueOrderByIsDefaultDescIdDesc(userId).firstOrNull()

    private fun requireEnabled() {
        require(tossPaymentProperties.enabled) { "토스 결제가 비활성화되어 있습니다. payment.toss.enabled=true 로 설정하세요." }
        require(tossPaymentProperties.secretKey.isNotBlank()) { "payment.toss.secret-key 가 비어 있습니다." }
        require(tossPaymentProperties.clientKey.isNotBlank()) { "payment.toss.client-key 가 비어 있습니다." }
    }

    private fun customerKeyOf(userId: Long): String {
        customerRepository.findByUserId(userId)?.let { return it.customerKey }
        return try {
            self.insertCustomerKey(userId)
        } catch (ex: DataIntegrityViolationException) {
            self.findStoredCustomerKey(userId)
                ?: throw IllegalStateException("customerKey 저장에 실패했습니다. userId=$userId", ex)
        }
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, readOnly = true)
    fun findStoredCustomerKey(userId: Long): String? = customerRepository.findByUserId(userId)?.customerKey

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    fun insertCustomerKey(userId: Long): String {
        customerRepository.findByUserId(userId)?.let { return it.customerKey }
        val created =
            TossBillingCustomer(
                userId = userId,
                customerKey = UUID.randomUUID().toString(),
            )
        return customerRepository.saveAndFlush(created).customerKey
    }

    private fun parseDateTime(raw: String?): LocalDateTime? = IdolGlowDateTimes.parseDateTime(raw)

    companion object {
        private val log = LoggerFactory.getLogger(TossBillingService::class.java)

        const val PLAN_MONTHLY = "MONTHLY"
    }
}
