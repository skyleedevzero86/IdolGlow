package com.sleekydz86.idolglow.payment.application

import com.sleekydz86.idolglow.global.infrastructure.exception.CustomException
import com.sleekydz86.idolglow.global.infrastructure.exception.billing.BillingStartExceptionType
import com.sleekydz86.idolglow.payment.domain.TossBillingChargeStatus
import com.sleekydz86.idolglow.payment.domain.TossBillingSubscription
import com.sleekydz86.idolglow.payment.infrastructure.TossBillingChargeJpaRepository
import org.springframework.stereotype.Component
import java.time.LocalDateTime

@Component
class BillingStartPolicy(
    private val chargeRepository: TossBillingChargeJpaRepository,
    private val billingChargeTxService: BillingChargeTxService,
) {
    fun replay(
        subscription: TossBillingSubscription,
        requestId: String,
    ): StartedSubscription? {
        val charge = chargeRepository.findByOrderId(startOrderId(subscription.id, requestId)) ?: return null
        return when (charge.status) {
            TossBillingChargeStatus.DONE -> StartedSubscription(subscription.id, null)
            TossBillingChargeStatus.PENDING -> StartedSubscription(subscription.id, charge.id)
            else -> null
        }
    }

    fun assertCanStart(
        subscription: TossBillingSubscription,
        now: LocalDateTime,
    ) {
        if (subscription.isMembershipActive(now)) {
            throw CustomException(BillingStartExceptionType.ALREADY_ACTIVE)
        }
        if (chargeRepository.existsBySubscriptionIdAndStatus(subscription.id, TossBillingChargeStatus.PENDING)) {
            throw CustomException(BillingStartExceptionType.START_IN_PROGRESS)
        }
    }

    fun openStartCharge(
        subscription: TossBillingSubscription,
        requestId: String,
    ): Long {
        val orderId = startOrderId(subscription.id, requestId)
        val failed =
            chargeRepository.findByOrderId(orderId)
                ?: return billingChargeTxService.openCharge(subscription, orderId).charge.id
        require(failed.amount + failed.creditUsed == subscription.amount) {
            "같은 구매 요청으로 다른 이용권을 결제할 수 없습니다. 새로 구매해 주세요. orderId=$orderId"
        }
        failed.clearFailureForRetry()
        failed.billingMethod = subscription.billingMethod
        return failed.id
    }

    companion object {
        fun startOrderId(
            subscriptionId: Long,
            requestId: String,
        ): String = "sub-$subscriptionId-s${requestId.replace("-", "").lowercase()}"
    }
}

data class StartedSubscription(
    val subscriptionId: Long,
    val chargeId: Long?,
)
