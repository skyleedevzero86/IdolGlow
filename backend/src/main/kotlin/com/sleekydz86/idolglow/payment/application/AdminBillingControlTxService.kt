package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.AdminBillingExceptionType
import com.sleekydz86.idolglow.payment.domain.TossBillingCharge
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.domain.canScheduleCancel
import com.sleekydz86.idolglow.payment.domain.canWithdrawCancel
import com.sleekydz86.idolglow.payment.domain.isCancelable
import com.sleekydz86.idolglow.payment.domain.isRetryable
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingMethodJpaRepository
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingSubscriptionJpaRepository
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.LocalDateTime

data class AdminBillingTarget(
    val subscriptionId: Long,
    val userId: Long,
)

@Transactional(readOnly = true)
@Service
class AdminBillingControlTxService(
    private val subscriptionRepository: TossBillingSubscriptionJpaRepository,
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val methodRepository: TossBillingMethodJpaRepository,
) {
    fun forPlanChange(subscriptionId: Long): AdminBillingTarget = currentSubscription(subscriptionId).toTarget()

    fun forScheduleCancel(subscriptionId: Long): AdminBillingTarget {
        val subscription = currentSubscription(subscriptionId)
        conflictUnless(subscription.canScheduleCancel())
        return subscription.toTarget()
    }

    fun forWithdrawCancel(
        subscriptionId: Long,
        now: LocalDateTime,
    ): AdminBillingTarget {
        val subscription = currentSubscription(subscriptionId)
        conflictUnless(subscription.canWithdrawCancel(now))
        return subscription.toTarget()
    }

    fun forChargeCancel(
        subscriptionId: Long,
        chargeId: Long,
        now: LocalDateTime,
    ): AdminBillingTarget {
        val subscription = currentSubscription(subscriptionId)
        conflictUnless(chargeOf(subscription, chargeId).isCancelable(now))
        return subscription.toTarget()
    }

    fun forChargeRetry(
        subscriptionId: Long,
        chargeId: Long,
        methodId: Long,
    ): AdminBillingTarget {
        val subscription = currentSubscription(subscriptionId)
        conflictUnless(chargeOf(subscription, chargeId).isRetryable())
        methodRepository.findByIdAndUserIdAndActiveTrue(methodId, subscription.userId)
            ?: throw CustomException(AdminBillingExceptionType.METHOD_INVALID)
        return subscription.toTarget()
    }

    private fun currentSubscription(subscriptionId: Long): TossBillingSubscription {
        val subscription =
            subscriptionRepository.findById(subscriptionId).orElse(null)
                ?: throw CustomException(AdminBillingExceptionType.SUBSCRIPTION_NOT_FOUND)
        val current =
            subscriptionRepository.findByUserIdAndPlanCode(subscription.userId, TossBillingService.PLAN_MONTHLY)
        if (current?.id != subscription.id) {
            throw CustomException(AdminBillingExceptionType.NOT_CURRENT_SUBSCRIPTION)
        }
        return subscription
    }

    private fun chargeOf(
        subscription: TossBillingSubscription,
        chargeId: Long,
    ): TossBillingCharge =
        chargeRepository.findById(chargeId).orElse(null)?.takeIf { it.subscriptionId == subscription.id }
            ?: throw CustomException(AdminBillingExceptionType.CHARGE_NOT_FOUND)

    private fun conflictUnless(allowed: Boolean) {
        if (!allowed) {
            throw CustomException(AdminBillingExceptionType.STATE_CONFLICT)
        }
    }

    private fun TossBillingSubscription.toTarget(): AdminBillingTarget = AdminBillingTarget(id, userId)
}
