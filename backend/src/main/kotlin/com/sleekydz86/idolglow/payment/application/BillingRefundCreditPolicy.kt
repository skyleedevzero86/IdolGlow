package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingChargeCancelExceptionType
import com.sleekydz86.idolglow.payment.domain.BillingRefundReviewReason
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingPlanChange
import com.sleekydz86.idolglow.payment.domain.TossBillingPlanChangeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingPlanChangeJpaRepository
import org.springframework.stereotype.Component
import java.time.LocalDateTime

sealed interface RefundCreditDecision {
    data class Proceed(
        val creditForfeit: Long,
    ) : RefundCreditDecision

    data class Review(
        val reason: BillingRefundReviewReason,
    ) : RefundCreditDecision
}

@Component
class BillingRefundCreditPolicy(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val planChangeRepository: TossBillingPlanChangeJpaRepository,
) {
    fun assertNothingInFlight(subscriptionId: Long) {
        val pendingCharge =
            chargeRepository.existsBySubscriptionIdAndStatus(subscriptionId, TossBillingChargeStatus.PENDING)
        val pendingChange =
            planChangeRepository.existsBySubscriptionIdAndStatus(subscriptionId, TossBillingPlanChangeStatus.PENDING)
        if (pendingCharge || pendingChange) {
            throw CustomException(BillingChargeCancelExceptionType.CHARGE_IN_PROGRESS)
        }
    }

    fun decide(
        charge: TossBillingCharge,
        subscription: TossBillingSubscription?,
    ): RefundCreditDecision =
        when {
            planChangeRepository.findByChargeId(charge.id) != null ->
                RefundCreditDecision.Review(BillingRefundReviewReason.PLAN_CHANGE_CHARGE)
            charge.creditUsed > 0 -> RefundCreditDecision.Review(BillingRefundReviewReason.CHARGE_USED_CREDIT)
            subscription == null -> RefundCreditDecision.Proceed(0L)
            else -> decideForSubscription(charge, subscription, loadHistory(subscription.id))
        }

    fun creditSourceOf(subscriptionId: Long): Long? {
        val paid =
            chargeRepository
                .findAllBySubscriptionIdOrderByIdDesc(subscriptionId)
                .firstOrNull { it.status == TossBillingChargeStatus.DONE && it.approvedAt != null }
        val paidAt = paid?.approvedAt ?: return null
        val cardChangeSince =
            planChangeRepository.findAllBySubscriptionIdOrderByIdDesc(subscriptionId).any {
                it.status == TossBillingPlanChangeStatus.DONE &&
                    it.cardAmount > 0 &&
                    !(it.createdAt ?: paidAt).isBefore(paidAt)
            }
        return paid.id.takeIf { !cardChangeSince }
    }

    private fun decideForSubscription(
        charge: TossBillingCharge,
        subscription: TossBillingSubscription,
        history: CreditHistory,
    ): RefundCreditDecision {
        val balance = subscription.creditAmount
        val fromCharge = history.grantedFrom(charge.id)
        return when {
            balance > 0 && !history.explains(balance) ->
                RefundCreditDecision.Review(BillingRefundReviewReason.CREDIT_SOURCE_UNKNOWN)
            fromCharge == 0L -> RefundCreditDecision.Proceed(0L)
            history.usedSince(charge.approvedAt) || balance < fromCharge ->
                RefundCreditDecision.Review(BillingRefundReviewReason.CREDIT_USED)
            else -> RefundCreditDecision.Proceed(fromCharge)
        }
    }

    private fun loadHistory(subscriptionId: Long): CreditHistory =
        CreditHistory(
            changes =
                planChangeRepository
                    .findAllBySubscriptionIdOrderByIdDesc(subscriptionId)
                    .filter { it.status == TossBillingPlanChangeStatus.DONE },
            charges = chargeRepository.findAllBySubscriptionIdOrderByIdDesc(subscriptionId),
        )
}

private class CreditHistory(
    private val changes: List<TossBillingPlanChange>,
    private val charges: List<TossBillingCharge>,
) {
    private val settledCharges = charges.filter { it.status in SETTLED }

    fun explains(balance: Long): Boolean {
        if (changes.any { it.creditAdded > 0 && it.sourceChargeId == null }) {
            return false
        }
        val granted = changes.sumOf { it.creditAdded }
        val usedByChanges = changes.sumOf { it.creditUsed }
        val usedByCharges = settledCharges.sumOf { it.creditUsed }
        val forfeited =
            charges
                .filter { it.status == TossBillingChargeStatus.CANCELED }
                .filter { it.refundReviewReason != BillingRefundReviewReason.FORFEIT_SHORTFALL }
                .sumOf { it.creditForfeit }
        return granted - usedByChanges - usedByCharges - forfeited == balance
    }

    fun grantedFrom(chargeId: Long): Long = changes.filter { it.sourceChargeId == chargeId }.sumOf { it.creditAdded }

    fun usedSince(approvedAt: LocalDateTime?): Boolean {
        if (approvedAt == null) {
            return true
        }
        val byCharge = settledCharges.any { it.creditUsed > 0 && !(it.approvedAt ?: approvedAt).isBefore(approvedAt) }
        val byChange = changes.any { it.creditUsed > 0 && !(it.createdAt ?: approvedAt).isBefore(approvedAt) }
        return byCharge || byChange
    }

    companion object {
        private val SETTLED =
            setOf(TossBillingChargeStatus.DONE, TossBillingChargeStatus.CANCELING, TossBillingChargeStatus.CANCELED)
    }
}
