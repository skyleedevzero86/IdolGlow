package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.infrastructure.TossApiResponse
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossPaymentsApiClient
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock
import org.slf4j.LoggerFactory
import org.springframework.data.domain.PageRequest
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import java.time.LocalDateTime

data class BillingCancelReconcileTarget(
    val chargeId: Long,
    val orderId: String,
    val paymentKey: String,
    val cancelingSince: LocalDateTime,
)

@Component
class BillingChargeCancelReconcileScheduler(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val cancelTxService: BillingChargeCancelTxService,
    private val tossPaymentsApiClient: TossPaymentsApiClient,
    private val stuckPaymentAdminAlertService: StuckPaymentAdminAlertService,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Scheduled(fixedDelayString = "\${payment.toss.billing-cancel-reconcile-interval-ms:300000}")
    @SchedulerLock(
        name = "tossBillingCancelReconcile",
        lockAtLeastFor = "PT1M",
        lockAtMostFor = "PT4M",
    )
    fun reconcileCancelingCharges() {
        reconcileCancelingCharges(LocalDateTime.now())
    }

    fun reconcileCancelingCharges(now: LocalDateTime) {
        findTargets(now).forEach { target ->
            runCatching { reconcileOne(target, now) }
                .onFailure { error ->
                    log.warn(
                        "빌링 회차 취소 대사 실패 chargeId={} orderId={}",
                        target.chargeId,
                        target.orderId,
                        error,
                    )
                }
        }
    }

    private fun findTargets(now: LocalDateTime): List<BillingCancelReconcileTarget> =
        chargeRepository
            .findStaleByStatus(
                status = TossBillingChargeStatus.CANCELING,
                updatedBefore = now.minusMinutes(MIN_AGE_MINUTES),
                pageable = PageRequest.of(0, BATCH_SIZE),
            ).mapNotNull { charge ->
                val paymentKey = charge.paymentKey ?: return@mapNotNull null
                BillingCancelReconcileTarget(charge.id, charge.orderId, paymentKey, charge.updatedAt ?: now)
            }

    private fun reconcileOne(
        target: BillingCancelReconcileTarget,
        now: LocalDateTime,
    ) {
        val remote = tossPaymentsApiClient.getPayment(target.paymentKey)
        when (remoteStatus(remote)) {
            REMOTE_CANCELED ->
                cancelTxService.complete(
                    target.chargeId,
                    now,
                    remote.json?.let(TossPaymentResponseMapper::cancelTransactionKey),
                )
            REMOTE_DONE -> cancelTxService.revert(target.chargeId)
            else -> alertIfStale(target, remote, now)
        }
    }

    private fun remoteStatus(remote: TossApiResponse): String =
        if (remote.isSuccess2xx) {
            remote.json
                ?.path("status")
                ?.asText("")
                .orEmpty()
        } else {
            ""
        }

    private fun alertIfStale(
        target: BillingCancelReconcileTarget,
        remote: TossApiResponse,
        now: LocalDateTime,
    ) {
        if (target.cancelingSince.isAfter(now.minusMinutes(STALE_MINUTES))) {
            return
        }
        log.error(
            "빌링 회차 취소 결과가 30분 넘게 확인되지 않음, 관리자 확인 필요. chargeId={} orderId={} httpStatus={}",
            target.chargeId,
            target.orderId,
            remote.httpStatus,
        )
        stuckPaymentAdminAlertService.notifyOncePerDay(
            StuckPaymentAlert(
                subjectKey = "billing-cancel:${target.chargeId}",
                paymentId = target.chargeId.toString(),
                orderId = target.orderId,
                status = TossBillingChargeStatus.CANCELING.name,
                stuckSince = target.cancelingSince,
                lastTossLookup = tossLookupSummary(remote),
            ),
        )
    }

    companion object {
        private const val BATCH_SIZE = 5
        private const val MIN_AGE_MINUTES = 2L
        private const val STALE_MINUTES = 30L
        private const val REMOTE_CANCELED = "CANCELED"
        private const val REMOTE_DONE = "DONE"
    }
}
