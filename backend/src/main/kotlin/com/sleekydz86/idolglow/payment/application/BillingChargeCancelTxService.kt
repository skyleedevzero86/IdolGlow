package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.payment.domain.BillingChargeNotFoundException
import com.sleekydz86.idolglow.payment.domain.BillingRefundReviewReason
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.isCanceling
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import org.slf4j.LoggerFactory
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

sealed interface PreparedChargeCancel {
    val chargeId: Long

    data class Ready(
        override val chargeId: Long,
        val paymentKey: String,
    ) : PreparedChargeCancel

    data class NeedsReview(
        override val chargeId: Long,
        val reason: BillingRefundReviewReason,
    ) : PreparedChargeCancel
}

@Service
class BillingChargeCancelTxService(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
    private val refundCreditPolicy: BillingRefundCreditPolicy,
) {
    private val log = LoggerFactory.getLogger(javaClass)

    @Transactional
    fun prepare(
        userId: Long,
        chargeId: Long,
        now: LocalDateTime,
    ): PreparedChargeCancel {
        val charge = lockCharge(chargeId)
        if (charge.userId != userId) {
            throw BillingChargeNotFoundException("본인 결제 회차만 취소할 수 있습니다. chargeId=$chargeId")
        }
        val subscription = charge.subscriptionId?.let(subscriptionRepository::findByIdForUpdate)
        charge.assertCancelable(now)
        subscription?.let { refundCreditPolicy.assertNothingInFlight(it.id) }
        return when (val decision = refundCreditPolicy.decide(charge, subscription)) {
            is RefundCreditDecision.Review -> {
                charge.markRefundReview(decision.reason, now)
                PreparedChargeCancel.NeedsReview(charge.id, decision.reason)
            }
            is RefundCreditDecision.Proceed -> {
                charge.markCanceling(now, decision.creditForfeit)
                PreparedChargeCancel.Ready(chargeId = charge.id, paymentKey = charge.paymentKey!!)
            }
        }
    }

    @Transactional
    fun complete(
        chargeId: Long,
        now: LocalDateTime,
        transactionKey: String?,
    ) {
        val charge = lockCharge(chargeId)
        if (!charge.isCanceling()) {
            return
        }
        val subscription = charge.subscriptionId?.let(subscriptionRepository::findByIdForUpdate)
        charge.markCanceled(now, transactionKey)
        subscription?.let { forfeitCredit(charge, it, now) }
        subscription?.cancelImmediately(now)
    }

    @Transactional
    fun revert(chargeId: Long) {
        val charge = lockCharge(chargeId)
        if (charge.isCanceling()) {
            charge.revertCanceling()
        }
    }

    private fun forfeitCredit(
        charge: TossBillingCharge,
        subscription: TossBillingSubscription,
        now: LocalDateTime,
    ) {
        val amount = charge.creditForfeit
        if (amount == 0L) {
            return
        }
        if (subscription.creditAmount < amount) {
            charge.markRefundReview(BillingRefundReviewReason.FORFEIT_SHORTFALL, now)
            log.error(
                "환불 회차 적립금 회수 잔액 부족, 정산 검토로 넘김 chargeId={} subscriptionId={} forfeit={} balance={}",
                charge.id,
                subscription.id,
                amount,
                subscription.creditAmount,
            )
            return
        }
        subscription.useCredit(amount)
        log.info("환불 회차 적립금 회수 chargeId={} subscriptionId={} forfeit={}", charge.id, subscription.id, amount)
    }

    private fun lockCharge(chargeId: Long) =
        chargeRepository.findByIdForUpdate(chargeId)
            ?: throw BillingChargeNotFoundException("결제 회차를 찾을 수 없습니다. chargeId=$chargeId")
}
